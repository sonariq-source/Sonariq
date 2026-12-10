import Foundation

struct EnergySample: Codable { let time: Double; let energy: Double }
struct MixCandidate: Codable { let time: Double; let score: Double; let type: String }
struct TrackAnalysis: Codable {
    var status: String = ""          // "ready" when analysed
    var trackId: String = ""
    var duration: Double = 0
    var bpm: Double = 0
    var beatInterval: Double = 0
    var beatConfidence: Double = 0   // 0..1
    var downbeats: [Double] = []
    var phraseBoundaries: [Double] = []
    var firstBeat: Double = 0
    var audibleStartTime: Double? = nil
    var introEndTime: Double = 0
    var contentEndTime: Double = 0
    var outroStartTime: Double = 0
    var mixInTime: Double = 0
    var mixOutTime: Double = 0
    var mixInCandidates: [MixCandidate] = []
    var mixOutCandidates: [MixCandidate] = []
    var energyCurve: [EnergySample] = []       // ~0.5s spacing
    var lowEnergyCurve: [EnergySample] = []    // same times
    var vocalActivityMask: [Double] = []       // indexed like energyCurve
    var vocalEnvelope: [Double] = []           // indexed like energyCurve
    var vocalProbability: Double = 0
    var loudnessLufs: Double = 0               // 0 = unmeasured
    var isUsable: Bool { status == "ready" && bpm > 0 }
}
