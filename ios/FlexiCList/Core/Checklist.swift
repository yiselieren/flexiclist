import CryptoKit
import Foundation

struct ChecklistEntry: Codable, Identifiable, Equatable, Sendable {
    let id: String
    let description: String
    let action: String

    var text: String { action.isEmpty ? description : "\(description) - \(action)" }
}

struct ChecklistSection: Codable, Identifiable, Equatable, Sendable {
    let id: String
    let name: String
    var entries: [ChecklistEntry]
    let depth: Int

    init(id: String, name: String, entries: [ChecklistEntry], depth: Int = 0) {
        self.id = id
        self.name = name
        self.entries = entries
        self.depth = depth
    }

    private enum CodingKeys: String, CodingKey { case id, name, entries, depth }

    init(from decoder: Decoder) throws {
        let values = try decoder.container(keyedBy: CodingKeys.self)
        id = try values.decode(String.self, forKey: .id)
        name = try values.decode(String.self, forKey: .name)
        entries = try values.decode([ChecklistEntry].self, forKey: .entries)
        depth = try values.decodeIfPresent(Int.self, forKey: .depth) ?? 0
        guard (0...4).contains(depth) else { throw ChecklistError.corruptLibrary }
    }
}

struct Checklist: Codable, Equatable, Sendable {
    private static let infoStart = "<!-- flexiclist-info"
    private static let infoEnd = "-->"

    let title: String
    let sections: [ChecklistSection]
    let usesTopics: Bool
    let info: String?

    var markdown: String {
        var lines = ["# \(title)"]
        if let info {
            lines += ["", Self.infoStart, info, Self.infoEnd, ""]
        }
        for section in sections {
            if usesTopics { lines.append(String(repeating: "#", count: section.depth + 2) + " " + section.name) }
            lines += section.entries.map { "- \($0.text)" }
        }
        return lines.joined(separator: "\n")
    }

    static let maximumBytes = 1_048_576

    /// Sections are stored in Markdown order. Direct children form a navigation level.
    func children(of parentID: String? = nil) -> [ChecklistSection] {
        guard let parentID else { return sections.filter { $0.depth == 0 } }
        guard let index = sections.firstIndex(where: { $0.id == parentID }) else { return [] }
        let depth = sections[index].depth
        return sections.dropFirst(index + 1).prefix { $0.depth > depth }.filter { $0.depth == depth + 1 }
    }

    func entries(in sectionID: String) -> [ChecklistEntry] {
        guard let index = sections.firstIndex(where: { $0.id == sectionID }) else { return [] }
        let section = sections[index]
        return section.entries + sections.dropFirst(index + 1).prefix { $0.depth > section.depth }.flatMap(\.entries)
    }

    static func parse(_ markdown: String, enforceSizeLimit: Bool = true) throws -> Checklist {
        if enforceSizeLimit && markdown.utf8.count > maximumBytes { throw ChecklistError.tooLarge }
        var source = markdown
        if source.hasPrefix("\u{FEFF}") { source.removeFirst() }
        let lines = source.replacingOccurrences(of: "\r\n", with: "\n")
            .replacingOccurrences(of: "\r", with: "\n").components(separatedBy: "\n")
        var title: String?
        var sections: [ChecklistSection] = []
        var topicOccurrences: [String: [String: Int]] = [:]
        var activeSections: [Int] = []
        var entryOccurrences: [String: Int] = [:]
        var usesTopics = false
        var info: String?
        var infoLines: [String]?
        var infoStartLine = 0
        var allowInfo = true
        for (offset, line) in lines.enumerated() {
            let trimmed = line.trimmingCharacters(in: .whitespaces)
            let lineNumber = offset + 1
            if infoLines != nil {
                if trimmed == infoEnd {
                    let text = infoLines!.joined(separator: "\n")
                    info = text.isEmpty ? nil : text
                    infoLines = nil
                } else {
                    infoLines?.append(line)
                }
                continue
            }
            if trimmed.isEmpty { continue }
            if title == nil {
                guard line.hasPrefix("# ") else { throw ChecklistError.format(lineNumber) }
                let name = String(line.dropFirst(2)).trimmingCharacters(in: .whitespaces)
                guard !name.isEmpty else { throw ChecklistError.format(lineNumber) }
                title = name
                continue
            }
            if allowInfo && trimmed == infoStart {
                infoLines = []
                infoStartLine = lineNumber
                allowInfo = false
                continue
            }
            allowInfo = false
            if line.hasPrefix("#") {
                guard usesTopics || sections.isEmpty else { throw ChecklistError.format(lineNumber) }
                let level = line.prefix { $0 == "#" }.count
                let depth = level - 2
                guard (2...6).contains(level), depth <= activeSections.count,
                      line.dropFirst(level).hasPrefix(" ") else { throw ChecklistError.format(lineNumber) }
                let name = String(line.dropFirst(level + 1)).trimmingCharacters(in: .whitespaces)
                guard !name.isEmpty else { throw ChecklistError.format(lineNumber) }
                usesTopics = true
                activeSections = Array(activeSections.prefix(depth))
                let parentKey = activeSections.last.map { sections[$0].id + "/" } ?? ""
                topicOccurrences[parentKey, default: [:]][name, default: 0] += 1
                let occurrence = topicOccurrences[parentKey]![name]!
                let key = "\(parentKey)\(digest(name))/\(occurrence)"
                sections.append(ChecklistSection(id: key, name: name, entries: [], depth: depth))
                activeSections.append(sections.count - 1)
                entryOccurrences = [:]
            } else if line.hasPrefix("- ") {
                let text = String(line.dropFirst(2))
                let separator = text.range(of: " - ")
                let description = (separator.map { String(text[..<$0.lowerBound]) } ?? text)
                    .trimmingCharacters(in: .whitespaces)
                let action = (separator.map { String(text[$0.upperBound...]) } ?? "")
                    .trimmingCharacters(in: .whitespaces)
                guard !description.isEmpty else { throw ChecklistError.format(lineNumber) }
                if sections.isEmpty {
                    sections.append(ChecklistSection(id: "flat", name: title!, entries: []))
                }
                let normalized = action.isEmpty ? description : "\(description) - \(action)"
                entryOccurrences[normalized, default: 0] += 1
                let key = "\(sections.last!.id)/\(digest(normalized))/\(entryOccurrences[normalized]!)"
                sections[sections.count - 1].entries.append(
                    ChecklistEntry(id: key, description: description, action: action))
            } else {
                throw ChecklistError.format(lineNumber)
            }
        }
        if infoLines != nil { throw ChecklistError.format(infoStartLine) }
        guard let title else { throw ChecklistError.format(1) }
        return Checklist(title: title, sections: sections, usesTopics: usesTopics, info: info)
    }

    private static func digest(_ text: String) -> String {
        Data(SHA256.hash(data: Data(text.utf8))).base64EncodedString()
    }
}

struct ChecklistRecord: Codable, Identifiable, Equatable, Sendable {
    let id: UUID
    var checklist: Checklist
    var checked: Set<String> = []

    var totalCount: Int { checklist.sections.reduce(0) { $0 + $1.entries.count } }
    var passedCount: Int {
        checklist.sections.reduce(0) { count, section in
            count + section.entries.filter { checked.contains($0.id) }.count
        }
    }

    mutating func replace(with checklist: Checklist) {
        self.checklist = checklist
        checked.formIntersection(Set(checklist.sections.flatMap { $0.entries.map(\.id) }))
    }
}

enum ChecklistError: LocalizedError {
    case format(Int), tooLarge, invalidUTF8, httpsRequired, invalidResponse, missingRecord
    case unsupportedVersion, corruptLibrary

    var errorDescription: String? {
        switch self {
        case .format(let line): return "Invalid checklist at line \(line). Use # title, ## to ###### topics without skipping levels, and - items."
        case .tooLarge: return "Checklists must be at most 1 MiB."
        case .invalidUTF8: return "The checklist must be a UTF-8 text file."
        case .httpsRequired: return "Enter an HTTPS address for a Markdown file."
        case .invalidResponse: return "The server did not return a successful response."
        case .missingRecord: return "This checklist no longer exists."
        case .unsupportedVersion: return "This library was saved by a newer app version."
        case .corruptLibrary: return "The saved library is invalid. It has been left unchanged."
        }
    }
}
