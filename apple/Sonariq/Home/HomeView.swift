import SwiftUI
import MediaPlayer

/// Home: the live Sonariq feed first — greeting, recently played, then the
/// service's own shelves (quick picks, releases, charts, moods) as glass
/// cards and rows. The device library is an optional shelf at the bottom;
/// its permission never gates this tab.
struct HomeView: View {
    @EnvironmentObject var player: PlayerService
    @ObservedObject private var stats = ListeningStats.shared

    @State private var sections: [HomeSection] = []
    @State private var loading = true
    @State private var error: String?
    @State private var hasLoaded = false
    @State private var albums: [Album] = []
    @State private var playlists: [Playlist] = []
    @State private var authorized = false

    var body: some View {
        NavigationStack {
            ZStack {
                ArtworkBackdrop()
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 26) {
                        header
                        if loading && sections.isEmpty {
                            loadingState
                        } else if let error, sections.isEmpty {
                            errorState(error)
                        } else {
                            if !recentTracks.isEmpty { recentSection }
                            ForEach(sections) { section in homeSection(section) }
                        }
                        libraryShelf
                    }
                    .padding(.horizontal, 18)
                    .padding(.top, 10)
                    .padding(.bottom, 24)
                }
                .refreshable { await load(force: true) }
            }
            .navigationTitle("Home")
            .navigationBarTitleDisplayMode(.inline)
            .navigationDestination(for: Album.self) { AlbumDetailView(album: $0) }
            .navigationDestination(for: Playlist.self) { PlaylistDetailView(playlist: $0) }
        }
        .task {
            refreshLibraryState()
            if !hasLoaded { await load() }
        }
        .onAppear { refreshLibraryState() }
    }

    private var greeting: String {
        switch Calendar.current.component(.hour, from: Date()) {
        case 5..<12: return "Good morning"
        case 12..<18: return "Good afternoon"
        default: return "Good evening"
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(greeting)
                .font(.system(size: 34, weight: .bold, design: .rounded))
                .foregroundColor(Theme.text)
            Text("Your music, in glass.")
                .font(.subheadline)
                .foregroundColor(Theme.textDim)
        }
        .padding(.top, 4)
    }

    private var loadingState: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 10) {
                ProgressView().tint(Theme.accent)
                Text("Loading your feed…")
                    .foregroundColor(Theme.textDim)
                    .font(.subheadline)
            }
            ForEach(0..<3, id: \.self) { _ in
                HStack(spacing: 14) {
                    ForEach(0..<3, id: \.self) { _ in
                        RoundedRectangle(cornerRadius: 16)
                            .fill(Color.white.opacity(0.07))
                            .frame(width: 132, height: 132)
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16)
        .sonariqGlass(cornerRadius: 20)
    }

    private func errorState(_ message: String) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Label("Couldn't load Home", systemImage: "wifi.exclamationmark")
                .font(.headline)
                .foregroundColor(Theme.text)
            Text(message)
                .font(.subheadline)
                .foregroundColor(Theme.textDim)
            Button { Task { await load(force: true) } } label: {
                Label("Retry", systemImage: "arrow.clockwise")
                    .bold()
                    .foregroundColor(.black)
                    .padding(.horizontal, 18)
                    .padding(.vertical, 10)
                    .background(Theme.accent, in: Capsule())
            }
            .buttonStyle(.plain)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(18)
        .sonariqGlass(cornerRadius: 20)
    }

    private var recentTracks: [RemoteTrack] {
        stats.data.tracks.values
            .filter { !$0.key.hasPrefix("local-") }
            .sorted { $0.lastPlayedAt > $1.lastPlayedAt }
            .prefix(12)
            .map { record in
                RemoteTrack(
                    videoId: record.key, title: record.title, artist: record.artist,
                    album: "", duration: 0,
                    artworkURL: URL(string: "https://i.ytimg.com/vi/\(record.key)/hqdefault.jpg"),
                    isExplicit: false)
            }
    }

    private var recentSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            sectionHeader(title: "Recently played", subtitle: "Jump back in")
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 14) {
                    ForEach(Array(recentTracks.enumerated()), id: \.element.id) { index, track in
                        Button { player.playRemoteTracks(recentTracks, startingAt: index) } label: {
                            cardLabel(title: track.title, subtitle: track.artist,
                                      artworkURL: track.artworkURL, size: 132)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.vertical, 2)
            }
        }
    }

    @ViewBuilder
    private func homeSection(_ section: HomeSection) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            sectionHeader(title: section.title, subtitle: section.subtitle)
            if isRowSection(section) {
                VStack(spacing: 8) {
                    ForEach(Array(section.items.prefix(8))) { item in
                        homeItemRow(item, in: section)
                    }
                }
            } else {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(alignment: .top, spacing: 14) {
                        ForEach(section.items) { item in homeItemCard(item, in: section) }
                    }
                    .padding(.vertical, 2)
                }
            }
        }
    }

    private func isRowSection(_ section: HomeSection) -> Bool {
        let title = section.title.lowercased()
        return title.contains("quick picks") || title.contains("chart")
            || title.contains("trending") || title.contains("top songs")
    }

    @ViewBuilder
    private func homeItemCard(_ item: HomeItem, in section: HomeSection) -> some View {
        if let browseItem = item.browseItem {
            NavigationLink { BrowseDetailView(item: browseItem) } label: {
                cardLabel(title: item.title, subtitle: item.subtitle,
                          artworkURL: item.artworkURL, size: 148,
                          circular: browseItem.kind == .artist)
            }
            .buttonStyle(.plain)
        } else if let track = item.track {
            Button { play(track, in: section) } label: {
                cardLabel(title: item.title, subtitle: item.subtitle,
                          artworkURL: item.artworkURL, size: 148)
            }
            .buttonStyle(.plain)
        }
    }

    @ViewBuilder
    private func homeItemRow(_ item: HomeItem, in section: HomeSection) -> some View {
        if let browseItem = item.browseItem {
            NavigationLink { BrowseDetailView(item: browseItem) } label: { rowLabel(item) }
                .buttonStyle(.plain)
        } else if let track = item.track {
            Button { play(track, in: section) } label: { rowLabel(item) }
                .buttonStyle(.plain)
        }
    }

    private func play(_ track: RemoteTrack, in section: HomeSection) {
        let tracks = section.tracks
        guard let index = tracks.firstIndex(where: { $0.videoId == track.videoId }) else { return }
        player.playRemoteTracks(tracks, startingAt: index)
    }

    private func sectionHeader(title: String, subtitle: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title).font(.title3).bold().foregroundColor(Theme.text).lineLimit(2)
            if !subtitle.isEmpty {
                Text(subtitle).font(.caption).foregroundColor(Theme.textDim).lineLimit(2)
            }
        }
    }

    private func cardLabel(title: String, subtitle: String, artworkURL: URL?,
                           size: CGFloat, circular: Bool = false) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            if artworkURL == nil {
                ZStack {
                    RoundedRectangle(cornerRadius: 16).fill(Color.white.opacity(0.08))
                    Image(systemName: "music.note").font(.title).foregroundColor(Theme.accentSoft)
                }
                .frame(width: size, height: size)
                .sonariqGlass(cornerRadius: 16)
            } else {
                RemoteThumb(url: artworkURL, size: size, cornerRadius: circular ? size / 2 : 16)
                    .shadow(color: .black.opacity(0.35), radius: 12, y: 6)
            }
            Text(title).font(.subheadline).bold().foregroundColor(Theme.text)
                .lineLimit(2).frame(width: size, alignment: .leading)
            if !subtitle.isEmpty {
                Text(subtitle).font(.caption).foregroundColor(Theme.textDim)
                    .lineLimit(2).frame(width: size, alignment: .leading)
            }
        }
        .frame(width: size, alignment: .leading)
        .contentShape(Rectangle())
    }

    private func rowLabel(_ item: HomeItem) -> some View {
        HStack(spacing: 12) {
            RemoteThumb(url: item.artworkURL, size: 54, cornerRadius: 10)
            VStack(alignment: .leading, spacing: 2) {
                Text(item.title).foregroundColor(Theme.text).lineLimit(1)
                if !item.subtitle.isEmpty {
                    Text(item.subtitle).font(.caption).foregroundColor(Theme.textDim).lineLimit(1)
                }
            }
            Spacer()
            Image(systemName: item.track == nil ? "chevron.right" : "play.fill")
                .font(.caption).foregroundColor(Theme.textDim)
        }
        .padding(10)
        .frame(maxWidth: .infinity)
        .sonariqGlass(cornerRadius: 16)
        .contentShape(Rectangle())
    }

    @ViewBuilder
    private var libraryShelf: some View {
        if authorized {
            if !albums.isEmpty || !playlists.isEmpty {
                VStack(alignment: .leading, spacing: 12) {
                    sectionHeader(title: "Your library", subtitle: "On this device")
                    if !albums.isEmpty {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(alignment: .top, spacing: 14) {
                                ForEach(albums.prefix(20)) { album in
                                    NavigationLink(value: album) {
                                        VStack(alignment: .leading, spacing: 6) {
                                            AlbumArtwork(album: album, size: 130)
                                            Text(album.title).font(.subheadline).bold()
                                                .foregroundColor(Theme.text).lineLimit(1)
                                                .frame(width: 130, alignment: .leading)
                                            Text(album.artist).font(.caption)
                                                .foregroundColor(Theme.textDim).lineLimit(1)
                                                .frame(width: 130, alignment: .leading)
                                        }
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .padding(.vertical, 2)
                        }
                    }
                    ForEach(playlists.prefix(6)) { playlist in
                        NavigationLink(value: playlist) {
                            HStack(spacing: 12) {
                                PlaylistCoverView(playlist: playlist, size: 52)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(playlist.name).foregroundColor(Theme.text).lineLimit(1)
                                    Text("\(playlist.songs.count) songs")
                                        .font(.caption).foregroundColor(Theme.textDim)
                                }
                                Spacer()
                                Image(systemName: "chevron.right")
                                    .foregroundColor(Theme.textDim).font(.caption)
                            }
                            .padding(10)
                            .sonariqGlass(cornerRadius: 16)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        } else {
            HStack(spacing: 14) {
                Image(systemName: "music.note.list").font(.title2).foregroundColor(Theme.accentSoft)
                VStack(alignment: .leading, spacing: 3) {
                    Text("Your device library").font(.headline).foregroundColor(Theme.text)
                    Text("Optional — Home works without it.")
                        .font(.caption).foregroundColor(Theme.textDim)
                }
                Spacer()
                Button { requestAccess() } label: {
                    Text("Allow access").bold().foregroundColor(.black)
                        .padding(.horizontal, 14).padding(.vertical, 9)
                        .background(Theme.accent, in: Capsule())
                }
                .buttonStyle(.plain)
            }
            .padding(16)
            .sonariqGlass(cornerRadius: 20)
        }
    }

    private func load(force: Bool = false) async {
        if loading && hasLoaded && !force { return }
        loading = true
        do {
            sections = try await InnerTube.shared.homeFeed()
            error = nil
        } catch {
            if sections.isEmpty {
                self.error = (error as? LocalizedError)?.errorDescription
                    ?? "Check your connection and try again."
            }
        }
        loading = false
        hasLoaded = true
    }

    private func refreshLibraryState() {
        authorized = MPMediaLibrary.authorizationStatus() == .authorized
        if authorized {
            albums = MediaLibrary.albums()
            playlists = MediaLibrary.playlists()
        }
    }

    private func requestAccess() {
        MPMediaLibrary.requestAuthorization { newStatus in
            Task { @MainActor in
                authorized = newStatus == .authorized
                if authorized { refreshLibraryState() }
            }
        }
    }
}

/// Album artwork tile with a music-note fallback.
struct AlbumArtwork: View {
    var album: Album?
    var artwork: MPMediaItemArtwork?
    var size: CGFloat

    init(album: Album, size: CGFloat) {
        self.album = album
        self.artwork = album.artwork
        self.size = size
    }

    init(artwork: MPMediaItemArtwork?, size: CGFloat) {
        self.album = nil
        self.artwork = artwork
        self.size = size
    }

    var body: some View {
        Group {
            if let art = artwork,
               let img = art.image(at: CGSize(width: size * 2, height: size * 2)) {
                Image(uiImage: img).resizable()
            } else {
                RoundedRectangle(cornerRadius: 12)
                    .fill(Theme.surface2)
                    .overlay(
                        Image(systemName: "music.note")
                            .foregroundColor(Theme.accent)
                            .font(.title2)
                    )
            }
        }
        .frame(width: size, height: size)
        .cornerRadius(12)
    }
}
