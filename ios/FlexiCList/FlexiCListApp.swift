import SwiftUI

@main
struct FlexiCListApp: App {
    @StateObject private var store = ChecklistStore()

    init() { OriginalAppearance.migrateDefaults() }

    var body: some Scene {
        WindowGroup {
            LibraryView(store: store)
                .preferredColorScheme(.light)
                .task { await store.load() }
                .onOpenURL { url in
                    Task {
                        await store.load()
                        do { try await store.importFile(url) }
                        catch { store.errorMessage = error.localizedDescription }
                    }
                }
        }
    }
}
