import SwiftUI

/// Listening statistics, built only from real playback events the player
/// recorded: plays, seconds actually listened, and per-day totals.
struct StatsView: View {
    @ObservedObject private var stats = ListeningStats.shared

    var body: some View {
        ZStack {
            ArtworkBackdrop()
            List {
                Section {
                    statRow("Total listening", Self.formatDuration(stats.data.totalSeconds))
                    statRow("Tracks played", "\(stats.data.totalPlays)")
                    statRow("Today", Self.formatDuration(stats.secondsToday()))
                } header: {
                    Text("Overview").foregroundColor(Theme.textDim)
                }

                if !stats.topTracks(limit: 10).isEmpty {
                    Section {
                        ForEach(Array(stats.topTracks(limit: 10).enumerated()), id: \.element.key) { index, record in
                            HStack {
                                Text("\(index + 1)").foregroundColor(Theme.textDim)
                                    .frame(width: 24, alignment: .leading)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(record.title).foregroundColor(Theme.text)
                                        .lineLimit(1)
                                    Text(record.artist).foregroundColor(Theme.textDim)
                                        .font(.caption).lineLimit(1)
                                }
                                Spacer()
                                Text("\(record.plays)×").foregroundColor(Theme.textDim)
                            }
                        }
                    } header: {
                        Text("Top tracks").foregroundColor(Theme.textDim)
                    }
                }

                if !stats.topArtists(limit: 10).isEmpty {
                    Section {
                        ForEach(Array(stats.topArtists(limit: 10).enumerated()), id: \.offset) { _, row in
                            HStack {
                                Text(row.artist).foregroundColor(Theme.text).lineLimit(1)
                                Spacer()
                                Text("\(row.plays)× · \(Self.formatDuration(row.seconds))")
                                    .foregroundColor(Theme.textDim)
                            }
                        }
                    } header: {
                        Text("Top artists").foregroundColor(Theme.textDim)
                    }
                }

                if !recentDays.isEmpty {
                    Section {
                        ForEach(recentDays, id: \.day) { entry in
                            HStack {
                                Text(entry.day).foregroundColor(Theme.text)
                                Spacer()
                                Text(Self.formatDuration(entry.seconds))
                                    .foregroundColor(Theme.textDim)
                            }
                        }
                    } header: {
                        Text("Last 7 days").foregroundColor(Theme.textDim)
                    }
                }

                if stats.data.totalPlays == 0 {
                    Section {
                        Text("Nothing here yet — play a song and your listening will show up.")
                            .foregroundColor(Theme.textDim)
                    }
                }
            }
            .listStyle(.insetGrouped)
            .scrollContentBackground(.hidden)
        }
        .navigationTitle("Your listening")
    }

    private func statRow(_ label: String, _ value: String) -> some View {
        HStack {
            Text(label).foregroundColor(Theme.text)
            Spacer()
            Text(value).foregroundColor(Theme.textDim)
        }
    }

    /// The last seven day-keys that have any listening, newest first.
    private var recentDays: [(day: String, seconds: Double)] {
        stats.data.dailySeconds
            .filter { $0.value > 0 }
            .sorted { $0.key > $1.key }
            .prefix(7)
            .map { (day: $0.key, seconds: $0.value) }
    }

    static func formatDuration(_ seconds: Double) -> String {
        let total = Int(seconds.rounded())
        let hours = total / 3600
        let minutes = (total % 3600) / 60
        if hours > 0 { return "\(hours)h \(minutes)m" }
        if minutes > 0 { return "\(minutes)m" }
        return "\(total)s"
    }
}
