import Combine
import Foundation

@MainActor
final class ChecklistStore: ObservableObject {
    @Published private(set) var records: [ChecklistRecord] = []
    @Published var errorMessage: String?
    @Published private(set) var isLoading = true
    private let repository: LibraryRepository
    private var revision = -1

    init() {
        let directory = URL.applicationSupportDirectory.appendingPathComponent("FlexiCList", isDirectory: true)
        repository = LibraryRepository(directory: directory)
    }

    func load() async {
        isLoading = true
        defer { isLoading = false }
        do {
            let seeds = try await Task.detached {
                let names = ["C172-Hebrew-Normal", "C172-Hebrew-Emergency",
                             "C172-English", "C172-DI"]
                return try names.map { name in
                    guard let url = Bundle.main.url(forResource: name, withExtension: "md") else {
                        throw CocoaError(.fileNoSuchFile)
                    }
                    return try String(contentsOf: url, encoding: .utf8)
                }
            }.value
            apply(try await repository.load(seeds: seeds))
        } catch { errorMessage = error.localizedDescription }
    }

    func add(markdown: String) async throws {
        let checklist = try await parse(markdown)
        apply(try await repository.add(checklist))
    }

    func update(id: UUID, markdown: String) async throws {
        let checklist = try await parse(markdown)
        apply(try await repository.update(id: id, checklist: checklist))
    }

    func delete(id: UUID) async throws { apply(try await repository.delete(id: id)) }
    func move(from: IndexSet, to: Int) async throws {
        apply(try await repository.move(from: from, to: to))
    }
    func setChecked(recordID: UUID, key: String, checked: Bool) async throws {
        apply(try await repository.setChecked(id: recordID, key: key, checked: checked))
    }
    func reset(id: UUID) async throws { apply(try await repository.reset(id: id)) }

    func importFile(_ url: URL) async throws {
        let text = try await Task.detached {
            let access = url.startAccessingSecurityScopedResource()
            defer { if access { url.stopAccessingSecurityScopedResource() } }
            // Coordinate with Files providers, including documents downloaded from iCloud.
            let coordinator = NSFileCoordinator()
            var coordinationError: NSError?
            var result: Result<String, Error>?
            coordinator.coordinate(readingItemAt: url, options: [], error: &coordinationError) { readable in
                result = Result {
                    let handle = try FileHandle(forReadingFrom: readable)
                    defer { try? handle.close() }
                    let data = try handle.read(upToCount: Checklist.maximumBytes + 1) ?? Data()
                    guard data.count <= Checklist.maximumBytes else { throw ChecklistError.tooLarge }
                    guard let text = String(data: data, encoding: .utf8) else { throw ChecklistError.invalidUTF8 }
                    return text
                }
            }
            if let coordinationError { throw coordinationError }
            guard let result else { throw CocoaError(.fileReadUnknown) }
            return try result.get()
        }.value
        try await add(markdown: text)
    }

    func importURL(_ text: String) async throws {
        let text = try await ChecklistImporter.download(text)
        try await add(markdown: text)
    }

    private func parse(_ text: String) async throws -> Checklist {
        try await Task.detached { try Checklist.parse(text) }.value
    }

    private func apply(_ snapshot: LibrarySnapshot) {
        guard snapshot.revision >= revision else { return }
        revision = snapshot.revision
        records = snapshot.records
    }
}
