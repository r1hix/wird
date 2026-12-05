import SwiftUI
import Shared

struct ContentView: View {
    var body: some View {
        ZStack {
            Color("Background").ignoresSafeArea()
            Text(AppInfo.shared.name)
                .font(.system(size: 40, weight: .regular, design: .serif))
                .foregroundStyle(Color("Accent"))
        }
    }
}

#Preview {
    ContentView()
}
