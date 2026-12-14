import Foundation

struct LibrarySnapshot: Sendable {
    let revision: Int
    let records: [ChecklistRecord]
}

/// All disk operations and mutations run on this actor, away from the UI executor.
actor LibraryRepository {
    private struct Library: Codable {
        var version = 2
        var records: [ChecklistRecord]
    }

    private let file: URL
    private var records: [ChecklistRecord]?
    private var revision = 0

    init(directory: URL) { file = directory.appendingPathComponent("library.json") }

    func load(seeds: [String]) throws -> LibrarySnapshot {
        if let records { return LibrarySnapshot(revision: revision, records: records) }
        if FileManager.default.fileExists(atPath: file.path) {
            let data = try Data(contentsOf: file)
            let library = try JSONDecoder().decode(Library.self, from: data)
            guard (1...2).contains(library.version) else { throw ChecklistError.unsupportedVersion }
            guard Set(library.records.map(\.id)).count == library.records.count else {
                throw ChecklistError.corruptLibrary
            }
            // Derive keys again instead of trusting serialized identifiers.
            let validated = try library.records.map { record -> ChecklistRecord in
                var copy = record
                copy.replace(with: try Checklist.parse(record.checklist.markdown, enforceSizeLimit: false))
                return copy
            }
            records = validated
            return LibrarySnapshot(revision: revision, records: validated)
        }
        let initial = try seeds.map { ChecklistRecord(id: UUID(), checklist: try Checklist.parse($0)) }
        return try save(initial)
    }

    func add(_ checklist: Checklist) throws -> LibrarySnapshot {
        var next = try loaded()
        next.append(ChecklistRecord(id: UUID(), checklist: checklist))
        return try save(next)
    }

    func update(id: UUID, checklist: Checklist) throws -> LibrarySnapshot {
        var next = try loaded()
        guard let index = next.firstIndex(where: { $0.id == id }) else { throw ChecklistError.missingRecord }
        next[index].replace(with: checklist)
        return try save(next)
    }

    func delete(id: UUID) throws -> LibrarySnapshot {
        var next = try loaded()
        next.removeAll { $0.id == id }
        return try save(next)
    }

    func move(from offsets: IndexSet, to destination: Int) throws -> LibrarySnapshot {
        let current = try loaded()
        guard destination >= 0, destination <= current.count,
              offsets.allSatisfy({ current.indices.contains($0) }) else { return snapshot(current) }
        let moving = offsets.sorted().map { current[$0] }
        var next = current.enumerated().filter { !offsets.contains($0.offset) }.map(\.element)
        let target = destination - offsets.filter { $0 < destination }.count
        next.insert(contentsOf: moving, at: target)
        return try save(next)
    }

    func setChecked(id: UUID, key: String, checked: Bool) throws -> LibrarySnapshot {
        var next = try loaded()
        guard let index = next.firstIndex(where: { $0.id == id }) else { throw ChecklistError.missingRecord }
        guard next[index].checklist.sections.contains(where: { $0.entries.contains(where: { $0.id == key }) })
        else { throw ChecklistError.missingRecord }
        if checked { next[index].checked.insert(key) } else { next[index].checked.remove(key) }
        return try save(next)
    }

    func reset(id: UUID) throws -> LibrarySnapshot {
        var next = try loaded()
        guard let index = next.firstIndex(where: { $0.id == id }) else { throw ChecklistError.missingRecord }
        next[index].checked = []
        return try save(next)
    }

    private func loaded() throws -> [ChecklistRecord] {
        guard let records else { throw ChecklistError.corruptLibrary }
        return records
    }

    private func snapshot(_ records: [ChecklistRecord]) -> LibrarySnapshot {
        LibrarySnapshot(revision: revision, records: records)
    }

    private func save(_ next: [ChecklistRecord]) throws -> LibrarySnapshot {
        let data = try JSONEncoder().encode(Library(records: next))
        try FileManager.default.createDirectory(at: file.deletingLastPathComponent(),
                                                withIntermediateDirectories: true)
        try data.write(to: file, options: .atomic)
        records = next
        revision += 1
        return snapshot(next)
    }
}
