import Foundation
import XCTest
@testable import DevTimer

@MainActor
final class DevTimerTests: XCTestCase {
    private let keysToClear = [
        "devtimer_c41_rolls_processed",
        "devtimer_c41_max_rolls",
        "devtimer_bw_session_v1",
        "devtimer_c41_session_v1",
        "devtimer_selected_tab",
        "devtimer_safelight_mode"
    ]

    override func setUp() {
        super.setUp()
        clearDefaults()
    }

    override func tearDown() {
        clearDefaults()
        super.tearDown()
    }

    private func clearDefaults() {
        for key in keysToClear {
            UserDefaults.standard.removeObject(forKey: key)
        }
    }

    func testBundleContainsChartAndAlarmSound() {
        XCTAssertNotNil(Bundle.main.url(forResource: "dev_chart", withExtension: "csv"))
        XCTAssertNotNil(Bundle.main.url(forResource: "alarm", withExtension: "wav"))
    }

    func testSharedChartInitializesInsideIosBundle() {
        let store = AppStore()
        XCTAssertEqual(store.bw.selectedFilm, "Kodak Tri-X 400")
        XCTAssertEqual(store.bw.selectedDeveloper, "Kodak D-76")
        XCTAssertEqual(store.bw.selectedDilution, "Stock")
        XCTAssertEqual(store.bw.activeSpec.durationSeconds, 405)
    }

    func testAppStorePersistsAndRestoresBwAndC41Sessions() {
        let first = AppStore()
        first.bw.selectedFilm = "Ilford HP5 Plus 400"
        first.bw.stops = 1
        first.c41.updateRolls(count: 5)
        first.c41.updateMaxRolls(count: 20)
        first.saveSessions()

        let restored = AppStore()
        XCTAssertEqual(restored.bw.selectedFilm, "Ilford HP5 Plus 400")
        XCTAssertEqual(restored.bw.stops, 1)
        XCTAssertEqual(restored.c41.rollsProcessed, 5)
        XCTAssertEqual(restored.c41.maxRolls, 20)
    }
}
