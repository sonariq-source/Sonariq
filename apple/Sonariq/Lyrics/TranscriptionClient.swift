import Foundation

// MARK: - Transcription of the track's own audio file
//
// Sends the track's audio file to a transcription endpoint and reads
// back word- and segment-level timings. Nothing is transcribed when no
// key is configured, the file is missing, or the file is over the
// endpoint's size limit; every failure is a plain nil.

struct TranscribedWord {
    let text: String
    let startSec: Double
    let endSec: Double
}

struct TranscribedSegment {
    let text: String
    let startSec: Double
    let endSec: Double
}

enum TranscriptionClient {
    private static let endpoint = "https://api.groq.com/openai/v1/audio/transcriptions"
    private static let maxFileBytes = 25_000_000

    static var apiKey: String {
        (Bundle.main.infoDictionary?["TranscriptionApiKey"] as? String ?? "")
            .trimmingCharacters(in: .whitespaces)
    }

    static var isConfigured: Bool { !apiKey.isEmpty }

    /// Transcribes the audio file at [fileURL], returning its timed
    /// words and segments, or nil when transcription is unavailable or
    /// the response carries no words.
    static func transcribe(
        fileURL: URL,
        prompt: String?,
        model: String = "whisper-large-v3"
    ) async -> (words: [TranscribedWord], segments: [TranscribedSegment])? {
        let key = apiKey
        guard !key.isEmpty else { return nil }

        let fileManager = FileManager.default
        guard fileManager.fileExists(atPath: fileURL.path) else { return nil }
        guard let attributes = try? fileManager.attributesOfItem(atPath: fileURL.path),
              let size = (attributes[.size] as? NSNumber)?.intValue,
              size <= maxFileBytes else { return nil }
        guard let fileData = try? Data(contentsOf: fileURL),
              fileData.count <= maxFileBytes else { return nil }
        guard let url = URL(string: endpoint) else { return nil }

        let boundary = "Boundary-\(UUID().uuidString)"
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.timeoutInterval = 180
        request.setValue("Bearer \(key)", forHTTPHeaderField: "Authorization")
        request.setValue(
            "multipart/form-data; boundary=\(boundary)",
            forHTTPHeaderField: "Content-Type"
        )
        request.httpBody = multipartBody(
            boundary: boundary,
            fileData: fileData,
            filename: fileURL.lastPathComponent,
            model: model,
            prompt: prompt
        )

        guard let (data, response) = try? await URLSession.shared.data(for: request),
              let http = response as? HTTPURLResponse,
              (200..<300).contains(http.statusCode) else { return nil }
        return parseResponse(data)
    }

    // MARK: Multipart body

    private static func multipartBody(
        boundary: String,
        fileData: Data,
        filename: String,
        model: String,
        prompt: String?
    ) -> Data {
        var body = Data()

        func appendText(_ text: String) {
            body.append(Data(text.utf8))
        }
        func appendField(name: String, value: String) {
            appendText("--\(boundary)\r\n")
            appendText("Content-Disposition: form-data; name=\"\(name)\"\r\n")
            appendText("\r\n")
            appendText("\(value)\r\n")
        }

        let safeFilename = filename.replacingOccurrences(of: "\"", with: "_")
        appendText("--\(boundary)\r\n")
        appendText(
            "Content-Disposition: form-data; name=\"file\"; filename=\"\(safeFilename)\"\r\n"
        )
        appendText("Content-Type: application/octet-stream\r\n")
        appendText("\r\n")
        body.append(fileData)
        appendText("\r\n")

        appendField(name: "model", value: model)
        appendField(name: "response_format", value: "verbose_json")
        appendField(name: "timestamp_granularities[]", value: "word")
        appendField(name: "timestamp_granularities[]", value: "segment")
        if let prompt, !prompt.isEmpty {
            appendField(name: "prompt", value: prompt)
        }

        appendText("--\(boundary)--\r\n")
        return body
    }

    // MARK: Response parsing

    private static func parseResponse(
        _ data: Data
    ) -> (words: [TranscribedWord], segments: [TranscribedSegment])? {
        guard let object = try? JSONSerialization.jsonObject(with: data),
              let root = object as? [String: Any] else { return nil }

        func seconds(_ value: Any?) -> Double? {
            (value as? NSNumber)?.doubleValue
        }

        var words: [TranscribedWord] = []
        for entry in root["words"] as? [[String: Any]] ?? [] {
            guard let text = entry["word"] as? String,
                  let start = seconds(entry["start"]),
                  let end = seconds(entry["end"]) else { continue }
            words.append(TranscribedWord(text: text, startSec: start, endSec: end))
        }
        guard !words.isEmpty else { return nil }

        var segments: [TranscribedSegment] = []
        for entry in root["segments"] as? [[String: Any]] ?? [] {
            guard let text = entry["text"] as? String,
                  let start = seconds(entry["start"]),
                  let end = seconds(entry["end"]) else { continue }
            segments.append(TranscribedSegment(text: text, startSec: start, endSec: end))
        }
        return (words: words, segments: segments)
    }
}
