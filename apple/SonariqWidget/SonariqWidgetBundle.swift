import WidgetKit
import SwiftUI

@main
struct SonariqWidgetBundle: WidgetBundle {
    @WidgetBundleBuilder
    var body: some Widget {
        if #available(iOS 16.1, *) {
            NowPlayingLiveActivity()
        }
    }
}
