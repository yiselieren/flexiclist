import Foundation
import XCTest
@testable import FlexiCListCore

final class ChecklistTests: XCTestCase {
    func testInfoFormattingUsesOnlyExplicitMarkers() {
        let info = ChecklistInfoFormatter.format(
            "  First\tline\n**Bold&nbsp;text** <br>\n*literal* <i>tag</i> **unclosed  ")
        XCTAssertEqual(String(info.characters), "First line Bold\u{00A0}text\n*literal* <i>tag</i> **unclosed")
        let bold = info.runs.filter { $0.inlinePresentationIntent == .stronglyEmphasized }
            .map { String(info[$0.range].characters) }.joined()
        XCTAssertEqual(bold, "Bold\u{00A0}text")
    }

    func testInfoRoundTripPreservesItemIdentityAndEarlierLibraryRecords() throws {
        let original = try Checklist.parse("# Example\n## Topic\n- Item")
        let notes = "\n  Revision 2  \n\tמידע נוסף\n\n"
        let source = "# Example\n\n<!-- flexiclist-info\n\(notes)\n-->\n## Topic\n- Item"
        let checklist = try Checklist.parse(source)
        XCTAssertEqual(checklist.info, notes)
        XCTAssertEqual(checklist.sections, original.sections)
        XCTAssertEqual(try Checklist.parse(checklist.markdown), checklist)
        XCTAssertThrowsError(try Checklist.parse("# Example\n<!-- flexiclist-info\nUnclosed"))

        let stored = Data(#"{"title":"Example","sections":[],"usesTopics":false}"#.utf8)
        XCTAssertNil(try JSONDecoder().decode(Checklist.self, from: stored).info)
    }

    func testNestedTopicsRoundTripWithMixedItemsAndDuplicateNames() throws {
        let source = "# Flight\n## Before\n- Fuel\n### Checks\n- Door\n#### Checks\n- Window\n### Checks\n- Door\n## Taxi\n- Brake"
        let checklist = try Checklist.parse(source)
        XCTAssertEqual(checklist.sections.map(\.name), ["Before", "Checks", "Checks", "Checks", "Taxi"])
        XCTAssertEqual(checklist.children().map(\.name), ["Before", "Taxi"])
        XCTAssertEqual(checklist.children(of: checklist.sections[0].id).map(\.id),
                       [checklist.sections[1].id, checklist.sections[3].id])
        XCTAssertEqual(checklist.sections.map { checklist.entries(in: $0.id).count }, [4, 2, 1, 1, 1])
        XCTAssertEqual(try Checklist.parse(checklist.markdown), checklist)
        let parent = checklist.sections[0]
        XCTAssertTrue(checklist.sections[1].id.hasPrefix(parent.id + "/"))
        let entries = checklist.sections.flatMap(\.entries)
        XCTAssertEqual(Set(entries.map(\.id)).count, 5)
        let record = ChecklistRecord(id: UUID(), checklist: checklist, checked: [entries[2].id])
        XCTAssertEqual(record.totalCount, 5)
        XCTAssertEqual(record.passedCount, 1)
    }

    func testNestedHeadingDepthRulesMatchAndroid() throws {
        for source in ["# Test\n### Missing parent\n- A", "# Test\n## Parent\n#### Skip\n- A",
                       "# Test\n## Parent\n####### Too deep\n- A", "# Test\n## Parent\n###No space\n- A",
                       "# Test\n- Flat\n## Parent\n### Child\n- A"] {
            XCTAssertThrowsError(try Checklist.parse(source), source)
        }
        let deepest = "# Test\n## A\n### B\n#### C\n##### D\n###### E\n- Item"
        XCTAssertEqual(try Checklist.parse(deepest).sections.count, 5)
    }

    func testAddingNestedTopicsPreservesExistingParentProgress() throws {
        let original = try Checklist.parse("# Flight\n## Before\n- Fuel")
        let key = original.sections[0].entries[0].id
        var record = ChecklistRecord(id: UUID(), checklist: original, checked: [key])
        record.replace(with: try Checklist.parse("# Flight\n## Before\n- Fuel\n### Cabin\n- Door"))
        XCTAssertEqual(record.checked, [key])
        XCTAssertEqual(record.totalCount, 2)
        XCTAssertEqual(record.passedCount, 1)
    }

    func testURLImportUsesHTTPSAndRejectsCredentials() throws {
        XCTAssertEqual(try ChecklistImporter.url(for: " example.com/list.md ").absoluteString,
                       "https://example.com/list.md")
        for url in ["http://example.com/a.md", "file:///tmp/a.md", "https://u:p@example.com/a", ""] {
            XCTAssertThrowsError(try ChecklistImporter.url(for: url), url)
        }
    }

    func testFlatAndTopicRoundTripsIncludingHebrewAndBOM() throws {
        for source in ["\u{FEFF}# עברית\r\n- מנוע - בדוק\r\n- Radio\r\n",
                       "# Flight\n## Before start\n- Fuel - ON\n## Taxi\n- Brakes\n"] {
            let checklist = try Checklist.parse(source)
            XCTAssertEqual(try Checklist.parse(checklist.markdown), checklist)
            XCTAssertEqual(checklist.sections.flatMap(\.entries).count, 2)
        }
    }

    func testInvalidFormatAndSizeAreRejected() {
        for source in ["", "title", "# \n- Item", "# List\n- ", "# List\n## ",
                       "# List\n- Flat\n## Topic\n- Other", "# List\nprose"] {
            XCTAssertThrowsError(try Checklist.parse(source), source)
        }
        XCTAssertThrowsError(try Checklist.parse("# Title\n- " + String(repeating: "א", count: 524_288)))
    }

    func testSeparatesOnlyFirstActionDelimiter() throws {
        let item = try XCTUnwrap(Checklist.parse("# Test\n- Fuel - ON - verify").sections.first?.entries.first)
        XCTAssertEqual(item.description, "Fuel")
        XCTAssertEqual(item.action, "ON - verify")
    }

    func testEditRetainsUnchangedProgressAndDistinguishesDuplicates() throws {
        let initial = try Checklist.parse("# Flight\n## Start\n- Fuel\n- Fuel\n## Start\n- Fuel")
        let keys = initial.sections.flatMap { $0.entries.map(\.id) }
        XCTAssertEqual(Set(keys).count, 3)
        var record = ChecklistRecord(id: UUID(), checklist: initial, checked: Set(keys))
        record.replace(with: try Checklist.parse("# Renamed\n## Start\n- Added\n- Fuel\n- Changed\n## Start\n- Fuel"))
        XCTAssertEqual(record.passedCount, 2)
        XCTAssertEqual(record.totalCount, 4)
        XCTAssertFalse(record.checked.contains(keys[1]))
    }

    func testAllBundledChecklistsParse() throws {
        let root = URL(fileURLWithPath: #filePath).deletingLastPathComponent()
            .deletingLastPathComponent().deletingLastPathComponent()
        for name in ["C172-Hebrew-Normal", "C172-Hebrew-Emergency",
                     "C172-English", "C172-DI"] {
            let url = root.appendingPathComponent("app/src/main/res/raw/\(name).md")
            let checklist = try Checklist.parse(String(contentsOf: url, encoding: .utf8))
            if name != "C172-Hebrew-Emergency" {
                XCTAssertFalse(checklist.sections.isEmpty)
                XCTAssertTrue(checklist.sections.allSatisfy { !checklist.entries(in: $0.id).isEmpty })
            }
            XCTAssertEqual(try Checklist.parse(checklist.markdown), checklist)
        }
    }
}

final class LibraryTests: XCTestCase {
    private func temporaryDirectory() -> URL {
        FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
    }

    func testOldLibraryWithoutDepthRetainsIDsAndProgress() async throws {
        let directory = temporaryDirectory()
        defer { try? FileManager.default.removeItem(at: directory) }
        let checklist = try Checklist.parse("# Old\n## Before\n- Fuel")
        let record = ChecklistRecord(id: UUID(), checklist: checklist,
                                     checked: [checklist.sections[0].entries[0].id])
        let encoded = try JSONEncoder().encode(record)
        var json = try XCTUnwrap(JSONSerialization.jsonObject(with: encoded) as? [String: Any])
        var savedChecklist = try XCTUnwrap(json["checklist"] as? [String: Any])
        var sections = try XCTUnwrap(savedChecklist["sections"] as? [[String: Any]])
        for index in sections.indices { sections[index].removeValue(forKey: "depth") }
        savedChecklist["sections"] = sections
        json["checklist"] = savedChecklist
        let data = try JSONSerialization.data(withJSONObject: ["version": 1, "records": [json]])
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        try data.write(to: directory.appendingPathComponent("library.json"))
        let loaded = try await LibraryRepository(directory: directory).load(seeds: [])
        XCTAssertEqual(loaded.records, [record])
        XCTAssertEqual(try Data(contentsOf: directory.appendingPathComponent("library.json")), data)
    }

    func testNestedLibraryProgressSurvivesReloadAndEdits() async throws {
        let directory = temporaryDirectory()
        defer { try? FileManager.default.removeItem(at: directory) }
        let repository = LibraryRepository(directory: directory)
        let source = "# Flight\n## Before\n- Fuel\n### Cabin\n- Door"
        let initial = try await repository.load(seeds: [source])
        let record = initial.records[0]
        let childKey = record.checklist.sections[1].entries[0].id
        _ = try await repository.setChecked(id: record.id, key: childKey, checked: true)
        _ = try await repository.update(id: record.id,
            checklist: Checklist.parse(source + "\n### Outside\n- Wheel"))
        let loaded = try await LibraryRepository(directory: directory).load(seeds: [])
        XCTAssertEqual(loaded.records[0].checked, [childKey])
        XCTAssertEqual(loaded.records[0].totalCount, 3)
        XCTAssertEqual(loaded.records[0].passedCount, 1)
        let saved = try JSONSerialization.jsonObject(with: Data(contentsOf: directory.appendingPathComponent("library.json")))
        XCTAssertEqual((saved as? [String: Any])?["version"] as? Int, 2)
    }

    func testMaximumSizedImportSurvivesCanonicalizationAndReload() async throws {
        let directory = temporaryDirectory()
        defer { try? FileManager.default.removeItem(at: directory) }
        let source = "# T\n- " + String(repeating: "x", count: Checklist.maximumBytes - 6)
        let checklist = try Checklist.parse(source)
        XCTAssertLessThanOrEqual(checklist.markdown.utf8.count, Checklist.maximumBytes)
        XCTAssertEqual(try Checklist.parse(checklist.markdown), checklist)
        let repository = LibraryRepository(directory: directory)
        _ = try await repository.load(seeds: [])
        _ = try await repository.add(checklist)
        let result = try await LibraryRepository(directory: directory).load(seeds: [])
        XCTAssertEqual(result.records.first?.checklist, checklist)
    }

    func testProgressEditOrderResetAndDeletionSurviveReload() async throws {
        let directory = temporaryDirectory()
        defer { try? FileManager.default.removeItem(at: directory) }
        let repository = LibraryRepository(directory: directory)
        let initial = try await repository.load(seeds: ["# One\n- Fuel\n- Radio", "# Two\n- Brake"])
        let first = initial.records[0]
        let key = first.checklist.sections[0].entries[0].id
        _ = try await repository.setChecked(id: first.id, key: key, checked: true)
        _ = try await repository.update(id: first.id, checklist: Checklist.parse("# Renamed\n- Fuel\n- Added"))
        _ = try await repository.move(from: IndexSet(integer: 0), to: 2)
        let reloaded = try await LibraryRepository(directory: directory).load(seeds: [])
        XCTAssertEqual(reloaded.records.map(\.checklist.title), ["Two", "Renamed"])
        XCTAssertEqual(reloaded.records[1].checked, [key])
        _ = try await repository.reset(id: first.id)
        let reset = try await LibraryRepository(directory: directory).load(seeds: [])
        XCTAssertEqual(reset.records[1].passedCount, 0)
        for record in reset.records { _ = try await repository.delete(id: record.id) }
        let deleted = try await LibraryRepository(directory: directory).load(seeds: ["# Do not reseed\n- Item"])
        XCTAssertTrue(deleted.records.isEmpty)
    }

    func testCorruptLibraryIsNotOverwritten() async throws {
        let directory = temporaryDirectory()
        defer { try? FileManager.default.removeItem(at: directory) }
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let file = directory.appendingPathComponent("library.json")
        let original = Data("broken library".utf8)
        try original.write(to: file)
        do {
            _ = try await LibraryRepository(directory: directory).load(seeds: ["# New\n- Item"])
            XCTFail("Corrupt library must fail to load")
        } catch { XCTAssertEqual(try Data(contentsOf: file), original) }
    }

    func testFailedSaveLeavesPreviousState() async throws {
        let directory = temporaryDirectory()
        defer { try? FileManager.default.removeItem(at: directory) }
        let repository = LibraryRepository(directory: directory)
        let initial = try await repository.load(seeds: ["# One\n- Item"])
        let record = initial.records[0]
        let file = directory.appendingPathComponent("library.json")
        try FileManager.default.removeItem(at: file)
        try FileManager.default.createDirectory(at: file, withIntermediateDirectories: false)
        do {
            _ = try await repository.setChecked(id: record.id, key: record.checklist.sections[0].entries[0].id,
                                                checked: true)
            XCTFail("A failed write must be reported")
        } catch {
            let snapshot = try await repository.load(seeds: [])
            XCTAssertEqual(snapshot.records, initial.records)
        }
    }

    func testConcurrentUpdatesDoNotLoseProgress() async throws {
        let directory = temporaryDirectory()
        defer { try? FileManager.default.removeItem(at: directory) }
        let repository = LibraryRepository(directory: directory)
        let loaded = try await repository.load(seeds: ["# Flight\n- One\n- Two\n- Three"])
        let record = loaded.records[0]
        try await withThrowingTaskGroup(of: Void.self) { group in
            for entry in record.checklist.sections[0].entries {
                group.addTask { _ = try await repository.setChecked(id: record.id, key: entry.id, checked: true) }
            }
            try await group.waitForAll()
        }
        let result = try await LibraryRepository(directory: directory).load(seeds: [])
        XCTAssertEqual(result.records[0].passedCount, 3)
    }
}
