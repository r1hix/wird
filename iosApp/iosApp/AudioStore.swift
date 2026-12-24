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
        player.defaultRate = viewModel.uiState.value.playbackSpeed.multiplier
        player.actionAtItemEnd = viewModel.uiState.value.loopMode == .ayah ? .none : .advance
        stateTask = Task { [weak self] in
            for await next in viewModel.uiState {
                self?.state = next
            }
        }
        configureAudioObservers()
        configureRemoteCommands()
    }

    func playSurah(_ surah: Surah, startAyah: Int32) {
        lastSurah = surah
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
                player.playImmediately(atRate: state.playbackSpeed.multiplier)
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
            if state.loopMode == .surah {
                currentTrackIndex = 0
                loadQueue(startingAt: 0, autoPlay: true)
            } else {
                stop()
            }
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
        viewModel.onStopped()
    }

    func selectReciter(_ reciter: Reciter) {
        guard state.reciter != reciter else { return }
        viewModel.setReciter(reciter: reciter)
        if state.isActive, let surah = lastSurah, surah.id == state.currentSurahId?.int32Value {
            playSurah(surah, startAyah: state.currentAyahNumber?.int32Value ?? 1)
        }
    }

    func setPlaybackSpeed(_ speed: PlaybackSpeed) {
        viewModel.setPlaybackSpeed(speed: speed)
        player.defaultRate = speed.multiplier
        if player.timeControlStatus == .playing {
            player.rate = speed.multiplier
        }
        updateNowPlaying()
    }

    func setLoopMode(_ mode: LoopMode) {
        viewModel.setLoopMode(mode: mode)
        player.actionAtItemEnd = mode == .ayah ? .none : .advance
    }

    func cycleLoopMode() {
        let next = viewModel.cycleLoopMode()
        player.actionAtItemEnd = next == .ayah ? .none : .advance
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
        player.defaultRate = state.playbackSpeed.multiplier
        player.actionAtItemEnd = state.loopMode == .ayah ? .none : .advance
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
        let lastItem = items.last
        endObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime,
            object: nil,
            queue: .main
        ) { [weak self] note in
            guard let ended = note.object as? AVPlayerItem else { return }
            Task { @MainActor [weak self] in
                guard let self, ended === self.player.currentItem else { return }
                if self.state.loopMode == .ayah {
                    self.player.seek(to: .zero)
                    self.player.playImmediately(atRate: self.state.playbackSpeed.multiplier)
                } else if ended === lastItem {
                    if self.state.loopMode == .surah {
                        self.currentTrackIndex = 0
                        self.loadQueue(startingAt: 0, autoPlay: true)
                    } else {
                        self.stop()
                    }
                }
            }
        }
        observeItemStatus(player.currentItem)
        updateNowPlaying()
        syncState()
        if autoPlay {
            player.playImmediately(atRate: state.playbackSpeed.multiplier)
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
                        self.player.playImmediately(atRate: self.state.playbackSpeed.multiplier)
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
            MPNowPlayingInfoPropertyPlaybackRate: player.timeControlStatus == .playing ? Double(state.playbackSpeed.multiplier) : 0.0,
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
}
