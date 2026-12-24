import ActivityKit
import AVFoundation
import MediaPlayer
import Observation
import Shared
import SwiftUI

/// Bridges the shared `QuranAudioViewModel` to `AVQueuePlayer`, `MPNowPlayingInfoCenter`,
/// and `MPRemoteCommandCenter` for background ayah streaming and lock-screen controls.
@MainActor
@Observable
final class AudioStore {
    private(set) var state: AudioPlaybackState

    private let viewModel: QuranAudioViewModel
    private var stateTask: Task<Void, Never>?

    var sharedStateFlow: SkieSwiftStateFlow<AudioPlaybackState> {
        viewModel.uiState
    }

    private let player = AVQueuePlayer()
    private var tracks: [AyahAudioTrack] = []
    private var currentTrackIndex: Int = 0
    private var lastSurah: Surah?
    private var ayahsByNumber: [Int32: Ayah] = [:]
    private var activeScript: QuranScript = .uthmani
    private var liveActivityId: String?
    private var lastActivityState: WirdAudioActivityAttributes.ContentState?

    private var itemObservation: NSKeyValueObservation?
    private var timeControlObservation: NSKeyValueObservation?
    private var statusObservation: NSKeyValueObservation?
    private var endObserver: NSObjectProtocol?
    private var interruptionObserver: NSObjectProtocol?
    private var remoteCommandsConfigured = false

    init() {
        let viewModel = AudioFactory_iosKt.createQuranAudioViewModel()
        self.viewModel = viewModel
        self.state = viewModel.uiState.value
        stateTask = Task { [weak self] in
            for await next in viewModel.uiState {
                self?.state = next
                self?.syncLiveActivity(with: next)
            }
        }
        configureAudioObservers()
        configureRemoteCommands()
        configureLiveActivityBridge()
    }

    func updateScript(_ script: QuranScript) {
        guard activeScript != script else { return }
        activeScript = script
        syncLiveActivity(with: state)
    }

    func playSurah(_ surah: Surah, startAyah: Int32, ayahs: [Ayah] = []) {
        lastSurah = surah
        if !ayahs.isEmpty {
            ayahsByNumber = Dictionary(uniqueKeysWithValues: ayahs.map { ($0.ayahNumber, $0) })
        } else if ayahsByNumber.values.first?.surahId != surah.id {
            ayahsByNumber = [:]
        }
        let resolved = viewModel.preparePlayback(surah: surah, startAyahNumber: startAyah)
        guard !resolved.isEmpty else { return }
        tracks = resolved
        let idx = max(0, min(Int(startAyah) - 1, resolved.count - 1))
        currentTrackIndex = idx
        activateAudioSession()
        loadQueue(startingAt: idx, autoPlay: true)
    }

    func togglePlayPause() {
        guard !tracks.isEmpty else { return }
        if player.timeControlStatus == .playing || player.timeControlStatus == .waitingToPlayAtSpecifiedRate {
            player.pause()
            syncState()
        } else {
            activateAudioSession()
            if player.currentItem == nil {
                loadQueue(startingAt: currentTrackIndex, autoPlay: true)
            } else {
                player.play()
            }
            syncState()
        }
    }

    func skipPrevious() {
        guard !tracks.isEmpty else { return }
        if player.currentTime().seconds > 3.0 {
            player.seek(to: .zero)
            updateNowPlaying()
            return
        }
        let target = max(0, currentTrackIndex - 1)
        currentTrackIndex = target
        loadQueue(startingAt: target, autoPlay: true)
    }

    func skipNext() {
        guard !tracks.isEmpty else { return }
        let target = currentTrackIndex + 1
        guard target < tracks.count else {
            stop()
            return
        }
        currentTrackIndex = target
        loadQueue(startingAt: target, autoPlay: true)
    }

    func stop() {
        if let endObserver {
            NotificationCenter.default.removeObserver(endObserver)
            self.endObserver = nil
        }
        player.pause()
        player.removeAllItems()
        tracks = []
        currentTrackIndex = 0
        clearNowPlaying()
        endLiveActivity()
        viewModel.onStopped()
    }

    func selectReciter(_ reciter: Reciter) {
        guard state.reciter != reciter else { return }
        viewModel.setReciter(reciter: reciter)
        if state.isActive, let surah = lastSurah, surah.id == state.currentSurahId?.int32Value {
            playSurah(
                surah,
                startAyah: state.currentAyahNumber?.int32Value ?? 1,
                ayahs: Array(ayahsByNumber.values)
            )
        }
    }

    func clearCache() {
        viewModel.clearCache()
    }

    // MARK: - Private Player Wiring

    private func activateAudioSession() {
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playback, mode: .spokenAudio, options: [])
            try session.setActive(true)
        } catch {
            viewModel.reportError(message: "Audio session unavailable.")
        }
    }

    private func loadQueue(startingAt index: Int, autoPlay: Bool) {
        player.pause()
        player.removeAllItems()
        let items = tracks[index...].compactMap { makePlayerItem(for: $0) }
        guard !items.isEmpty else {
            viewModel.reportError(message: "Unable to load audio.")
            return
        }
        for item in items {
            player.insert(item, after: nil)
        }
        if let endObserver {
            NotificationCenter.default.removeObserver(endObserver)
            self.endObserver = nil
        }
        if let lastItem = items.last {
            endObserver = NotificationCenter.default.addObserver(
                forName: .AVPlayerItemDidPlayToEndTime,
                object: lastItem,
                queue: .main
            ) { [weak self] _ in
                Task { @MainActor [weak self] in
                    self?.stop()
                }
            }
        }
        observeItemStatus(player.currentItem)
        updateNowPlaying()
        syncState()
        if autoPlay {
            player.play()
        }
    }

    private func makePlayerItem(for track: AyahAudioTrack) -> AVPlayerItem? {
        let url: URL?
        if let localPath = track.localPath, !localPath.isEmpty {
            url = URL(fileURLWithPath: localPath)
        } else {
            url = URL(string: track.remoteUrl)
        }
        guard let validUrl = url else { return nil }
        return AVPlayerItem(url: validUrl)
    }

    private func configureAudioObservers() {
        itemObservation = player.observe(\.currentItem, options: [.new]) { [weak self] _, _ in
            Task { @MainActor [weak self] in
                guard let self else { return }
                self.observeItemStatus(self.player.currentItem)
                self.syncIndexFromCurrentItem()
                self.syncState()
                self.updateNowPlaying()
            }
        }

        timeControlObservation = player.observe(\.timeControlStatus, options: [.new]) { [weak self] _, _ in
            Task { @MainActor [weak self] in
                self?.syncState()
                self?.updateNowPlaying()
            }
        }

        interruptionObserver = NotificationCenter.default.addObserver(
            forName: AVAudioSession.interruptionNotification,
            object: AVAudioSession.sharedInstance(),
            queue: .main
        ) { [weak self] note in
            guard let info = note.userInfo,
                  let typeRaw = info[AVAudioSessionInterruptionTypeKey] as? UInt,
                  let type = AVAudioSession.InterruptionType(rawValue: typeRaw) else { return }
            let optionsRaw = info[AVAudioSessionInterruptionOptionKey] as? UInt ?? 0
            let shouldResume = AVAudioSession.InterruptionOptions(rawValue: optionsRaw).contains(.shouldResume)
            Task { @MainActor [weak self] in
                guard let self else { return }
                switch type {
                case .began:
                    self.player.pause()
                    self.syncState()
                case .ended:
                    if shouldResume && !self.tracks.isEmpty {
                        self.player.play()
                        self.syncState()
                    }
                @unknown default:
                    break
                }
            }
        }
    }

    private func observeItemStatus(_ item: AVPlayerItem?) {
        statusObservation?.invalidate()
        guard let item else { return }
        statusObservation = item.observe(\.status, options: [.new]) { [weak self] observed, _ in
            Task { @MainActor [weak self] in
                guard let self else { return }
                if observed.status == .failed {
                    self.viewModel.reportError(message: "Unable to stream audio. Check your connection.")
                }
            }
        }
    }

    private func syncIndexFromCurrentItem() {
        guard let current = player.currentItem,
              let asset = current.asset as? AVURLAsset else { return }
        let urlString = asset.url.absoluteString
        let fileName = asset.url.lastPathComponent
        if let matched = tracks.firstIndex(where: { track in
            if let local = track.localPath, URL(fileURLWithPath: local).absoluteString == urlString {
                return true
            }
            return track.remoteUrl == urlString || URL(string: track.remoteUrl)?.lastPathComponent == fileName
        }) {
            currentTrackIndex = matched
        }
    }

    private func syncState() {
        guard !tracks.isEmpty, currentTrackIndex < tracks.count else { return }
        let track = tracks[currentTrackIndex]
        let isPlaying = player.timeControlStatus == .playing
        let isBuffering = player.timeControlStatus == .waitingToPlayAtSpecifiedRate
        viewModel.updatePlaybackStatus(
            isPlaying: isPlaying,
            isBuffering: isBuffering,
            surahId: KotlinInt(int: track.surahId),
            ayahNumber: KotlinInt(int: track.ayahNumber)
        )
    }

    // MARK: - Lock Screen / Control Center

    private func configureRemoteCommands() {
        guard !remoteCommandsConfigured else { return }
        remoteCommandsConfigured = true
        let center = MPRemoteCommandCenter.shared()
        center.playCommand.isEnabled = true
        center.pauseCommand.isEnabled = true
        center.togglePlayPauseCommand.isEnabled = true
        center.nextTrackCommand.isEnabled = true
        center.previousTrackCommand.isEnabled = true

        center.playCommand.addTarget { [weak self] _ in
            Task { @MainActor [weak self] in
                guard let self, !self.tracks.isEmpty else { return }
                self.activateAudioSession()
                self.player.play()
                self.syncState()
            }
            return .success
        }
        center.pauseCommand.addTarget { [weak self] _ in
            Task { @MainActor [weak self] in
                guard let self else { return }
                self.player.pause()
                self.syncState()
            }
            return .success
        }
        center.togglePlayPauseCommand.addTarget { [weak self] _ in
            Task { @MainActor [weak self] in
                self?.togglePlayPause()
            }
            return .success
        }
        center.nextTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor [weak self] in
                self?.skipNext()
            }
            return .success
        }
        center.previousTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor [weak self] in
                self?.skipPrevious()
            }
            return .success
        }
    }

    private func updateNowPlaying() {
        guard !tracks.isEmpty, currentTrackIndex < tracks.count else {
            clearNowPlaying()
            return
        }
        let track = tracks[currentTrackIndex]
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: "\(track.surahName) · Ayah \(track.ayahNumber)",
            MPMediaItemPropertyArtist: track.reciter.displayName,
            MPMediaItemPropertyAlbumTitle: track.surahName,
            MPNowPlayingInfoPropertyPlaybackRate: player.timeControlStatus == .playing ? 1.0 : 0.0,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: player.currentTime().seconds.isFinite ? player.currentTime().seconds : 0.0,
        ]
        if let duration = player.currentItem?.duration.seconds, duration.isFinite && duration > 0 {
            info[MPMediaItemPropertyPlaybackDuration] = duration
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }

    private func clearNowPlaying() {
        MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
    }

    // MARK: - Live Activity & Dynamic Island

    private func configureLiveActivityBridge() {
        let bridge = WirdAudioActionBridge.shared
        bridge.onTogglePlayPause = { [weak self] in
            self?.togglePlayPause()
        }
        bridge.onNext = { [weak self] in
            self?.skipNext()
        }
        bridge.onPrevious = { [weak self] in
            self?.skipPrevious()
        }
    }

    private func syncLiveActivity(with playback: AudioPlaybackState) {
        guard playback.isActive,
              let surahId = playback.currentSurahId?.int32Value,
              let ayahNumber = playback.currentAyahNumber?.int32Value
        else {
            endLiveActivity()
            return
        }

        let currentAyah = ayahsByNumber[ayahNumber]
        let rawArabic = currentAyah?.textFor(script: activeScript) ?? ""
        let contentState = WirdAudioActivityAttributes.ContentState(
            surahId: Int(surahId),
            surahName: playback.currentSurahName ?? lastSurah?.nameSimple ?? "Surah \(surahId)",
            surahNameArabic: lastSurah?.nameArabic ?? "",
            ayahNumber: Int(ayahNumber),
            totalAyahs: Int(playback.totalAyahs),
            reciterName: playback.reciter.displayName,
            arabicText: WirdAudioActivityAttributes.ContentState.truncatedArabic(rawArabic),
            scriptRaw: activeScript == .indopak ? "indopak" : "uthmani",
            isPlaying: playback.isPlaying,
            isBuffering: playback.isBuffering
        )

        guard contentState != lastActivityState else { return }
        lastActivityState = contentState

        let content = ActivityContent(state: contentState, staleDate: nil)
        let targetId = liveActivityId
        if targetId != nil || !Activity<WirdAudioActivityAttributes>.activities.isEmpty {
            if targetId == nil {
                liveActivityId = Activity<WirdAudioActivityAttributes>.activities.first?.id
            }
            let resolvedId = liveActivityId
            Task.detached {
                let activities = Activity<WirdAudioActivityAttributes>.activities
                if let active = activities.first(where: { $0.id == resolvedId }) ?? activities.first {
                    await active.update(content)
                }
            }
        } else if ActivityAuthorizationInfo().areActivitiesEnabled {
            do {
                let created = try Activity.request(
                    attributes: WirdAudioActivityAttributes(),
                    content: content,
                    pushType: nil
                )
                liveActivityId = created.id
            } catch {
                // Live Activities can fail on unsupported devices or when disabled in Settings.
            }
        }
    }

    private func endLiveActivity() {
        lastActivityState = nil
        let targetId = liveActivityId
        liveActivityId = nil
        Task.detached {
            let activities = Activity<WirdAudioActivityAttributes>.activities
            let targets = targetId.map { id in activities.filter { $0.id == id } } ?? activities
            for activity in targets {
                await activity.end(nil, dismissalPolicy: .immediate)
            }
        }
    }
}
