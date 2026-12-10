import SwiftUI

/// Root view: Home, Search, Library, Queue, Equalizer, Settings.
///
/// Navigation is a floating glass dock instead of the system tab bar:
/// a horizontal pill along the bottom in portrait, and a vertical dock
/// down the leading edge in landscape, with the mini player as a
/// floating pill above/beside it. The selection highlight slides
/// between tabs.
struct ContentView: View {
    @EnvironmentObject var player: PlayerService
    @Environment(\.scenePhase) private var scenePhase
    @ObservedObject private var appLock = AppLockManager.shared
    @State private var showPlayer = false
    @State private var selection: Tab = .home
    @Namespace private var dockHighlight

    enum Tab: String, CaseIterable, Identifiable {
        case home, search, library, queue, equalizer, settings

        var id: String { rawValue }

        var label: String {
            switch self {
            case .home: return "Home"
            case .search: return "Search"
            case .library: return "Library"
            case .queue: return "Queue"
            case .equalizer: return "Equalizer"
            case .settings: return "Settings"
            }
        }

        var icon: String {
            switch self {
            case .home: return "house.fill"
            case .search: return "magnifyingglass"
            case .library: return "music.note.list"
            case .queue: return "list.bullet"
            case .equalizer: return "slider.horizontal.3"
            case .settings: return "gearshape.fill"
            }
        }
    }

    var body: some View {
        GeometryReader { geo in
            let landscape = geo.size.width > geo.size.height
            ZStack {
                tabContent
                    .padding(.leading, landscape ? 96 : 0)
                    .padding(.bottom, bottomInset(landscape: landscape))

                if landscape {
                    landscapeChrome
                } else {
                    portraitChrome
                }

                if appLock.isLocked {
                    AppLockView(lock: appLock)
                        .transition(.opacity)
                        .zIndex(10)
                } else if appLock.isCovered {
                    // Privacy cover for the app switcher.
                    ZStack {
                        Theme.background
                        Image(systemName: "lock.fill")
                            .font(.largeTitle)
                            .foregroundColor(Theme.textDim)
                    }
                    .ignoresSafeArea()
                    .zIndex(10)
                }
            }
            .animation(.easeInOut(duration: 0.25), value: appLock.isLocked)
        }
        .preferredColorScheme(.dark)
        .tint(Theme.accent)
        .sheet(isPresented: $showPlayer) {
            NowPlayingView()
                .presentationDragIndicator(.visible)
                .presentationCornerRadius(28)
        }
        .onAppear { appLock.noteLaunched() }
        .onChange(of: scenePhase) { _, phase in
            switch phase {
            case .background, .inactive:
                appLock.noteBackgrounded()
            case .active:
                appLock.noteActivated()
            @unknown default:
                break
            }
        }
    }

    private func bottomInset(landscape: Bool) -> CGFloat {
        let mini: CGFloat = player.currentSong != nil ? 76 : 0
        return landscape ? mini + 16 : mini + 88
    }

    // MARK: - Tab content

    private var tabContent: some View {
        TabView(selection: $selection) {
            HomeView()
                .toolbar(.hidden, for: .tabBar)
                .tag(Tab.home)
            SearchView()
                .toolbar(.hidden, for: .tabBar)
                .tag(Tab.search)
            LibraryView()
                .toolbar(.hidden, for: .tabBar)
                .tag(Tab.library)
            QueueView()
                .toolbar(.hidden, for: .tabBar)
                .tag(Tab.queue)
            EqualizerView()
                .toolbar(.hidden, for: .tabBar)
                .tag(Tab.equalizer)
            SettingsView()
                .toolbar(.hidden, for: .tabBar)
                .tag(Tab.settings)
        }
    }

    // MARK: - Chrome

    private var portraitChrome: some View {
        VStack(spacing: 10) {
            Spacer()
            if player.currentSong != nil {
                MiniPlayerView { showPlayer = true }
                    .padding(.horizontal, 14)
            }
            dock(axis: .horizontal)
                .padding(.horizontal, 14)
                .padding(.bottom, 6)
        }
    }

    private var landscapeChrome: some View {
        ZStack {
            HStack {
                dock(axis: .vertical)
                    .padding(.leading, 12)
                Spacer()
            }
            VStack {
                Spacer()
                if player.currentSong != nil {
                    MiniPlayerView { showPlayer = true }
                        .frame(maxWidth: 520)
                        .padding(.leading, 96)
                        .padding(.horizontal, 14)
                        .padding(.bottom, 10)
                }
            }
        }
    }

    // MARK: - Dock

    private func dock(axis: Axis) -> some View {
        Group {
            if axis == .horizontal {
                HStack(spacing: 2) {
                    ForEach(Tab.allCases) { tab in
                        dockButton(tab, axis: axis)
                    }
                }
                .padding(6)
            } else {
                VStack(spacing: 2) {
                    ForEach(Tab.allCases) { tab in
                        dockButton(tab, axis: axis)
                    }
                }
                .padding(6)
            }
        }
        .sonariqGlass(cornerRadius: axis == .horizontal ? 30 : 26)
    }

    private func dockButton(_ tab: Tab, axis: Axis) -> some View {
        let selected = selection == tab
        return Button {
            withAnimation(.spring(response: 0.38, dampingFraction: 0.82)) {
                selection = tab
            }
        } label: {
            VStack(spacing: 3) {
                ZStack(alignment: .topTrailing) {
                    Image(systemName: tab.icon)
                        .font(.system(size: 19, weight: .semibold))
                    if tab == .queue, player.queue.count > 0 {
                        Text("\(player.queue.count)")
                            .font(.system(size: 9, weight: .bold))
                            .foregroundColor(.black)
                            .padding(.horizontal, 4)
                            .padding(.vertical, 1)
                            .background(Theme.accent, in: Capsule())
                            .offset(x: 12, y: -7)
                    }
                }
                Text(tab.label)
                    .font(.system(size: 9, weight: .medium))
                    .lineLimit(1)
            }
            .foregroundColor(selected ? Theme.text : Theme.textDim)
            .frame(width: axis == .horizontal ? nil : 62,
                   height: 52)
            .frame(maxWidth: axis == .horizontal ? .infinity : nil)
            .background {
                if selected {
                    RoundedRectangle(cornerRadius: 22)
                        .fill(Color.white.opacity(0.20))
                        .overlay(
                            RoundedRectangle(cornerRadius: 22)
                                .strokeBorder(
                                    LinearGradient(
                                        colors: [.white.opacity(0.55), .white.opacity(0.12)],
                                        startPoint: .top, endPoint: .bottom),
                                    lineWidth: 1)
                        )
                        .matchedGeometryEffect(id: "dockSelection", in: dockHighlight)
                }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(tab.label)
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }
}
