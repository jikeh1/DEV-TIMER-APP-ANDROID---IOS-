import Foundation
import Shared

final class UserDefaultsRollStore: NSObject, RollStore {
    private let defaults = UserDefaults.standard
    private let rollsKey = "devtimer_c41_rolls_processed"
    private let maxRollsKey = "devtimer_c41_max_rolls"

    var rolls: Int32 {
        get { Int32(defaults.integer(forKey: rollsKey)) }
        set { defaults.set(Int(newValue), forKey: rollsKey) }
    }

    var maxRolls: Int32 {
        get {
            let stored = defaults.integer(forKey: maxRollsKey)
            return stored > 0 ? Int32(stored) : 24
        }
        set { defaults.set(Int(newValue), forKey: maxRollsKey) }
    }
}

enum SessionStorage {
    private static let defaults = UserDefaults.standard
    private static let bwKey = "devtimer_bw_session_v1"
    private static let c41Key = "devtimer_c41_session_v1"
    private static let selectedTabKey = "devtimer_selected_tab"
    private static let safelightKey = "devtimer_safelight_mode"

    static var selectedTab: Int {
        get { defaults.integer(forKey: selectedTabKey) }
        set { defaults.set(newValue, forKey: selectedTabKey) }
    }

    static var safelightMode: Bool {
        get { defaults.bool(forKey: safelightKey) }
        set { defaults.set(newValue, forKey: safelightKey) }
    }

    static func saveBw(_ json: String) {
        defaults.set(json, forKey: bwKey)
    }

    static func loadBw() -> String? {
        defaults.string(forKey: bwKey)
    }

    static func saveC41(_ json: String) {
        defaults.set(json, forKey: c41Key)
    }

    static func loadC41() -> String? {
        defaults.string(forKey: c41Key)
    }
}
