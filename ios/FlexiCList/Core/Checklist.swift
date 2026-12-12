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
}

struct Checklist: Codable, Equatable, Sendable {
    let title: String
    let sections: [ChecklistSection]
    let usesTopics: Bool

    var markdown: String {
        var lines = ["# \(title)"]
        for section in sections {
            if usesTopics { lines.append("## \(section.name)") }
            lines += section.entries.map { "- \($0.text)" }
        }
        return lines.joined(separator: "\n")
    }

    static let maximumBytes = 1_048_576

    static func parse(_ markdown: String, enforceSizeLimit: Bool = true) throws -> Checklist {
        if enforceSizeLimit && markdown.utf8.count > maximumBytes { throw ChecklistError.tooLarge }
        var source = markdown
        if source.hasPrefix("\u{FEFF}") { source.removeFirst() }
        let lines = source.replacingOccurrences(of: "\r\n", with: "\n")
            .replacingOccurrences(of: "\r", with: "\n").components(separatedBy: "\n")
        var title: String?
        var sections: [ChecklistSection] = []
        var topicOccurrences: [String: Int] = [:]
        var entryOccurrences: [String: Int] = [:]
        var usesTopics = false
        for (offset, line) in lines.enumerated() {
            let trimmed = line.trimmingCharacters(in: .whitespaces)
            if trimmed.isEmpty { continue }
            let lineNumber = offset + 1
            if title == nil {
                guard line.hasPrefix("# ") else { throw ChecklistError.format(lineNumber) }
                let name = String(line.dropFirst(2)).trimmingCharacters(in: .whitespaces)
                guard !name.isEmpty else { throw ChecklistError.format(lineNumber) }
                title = name
            } else if line.hasPrefix("## ") {
                guard usesTopics || sections.isEmpty else { throw ChecklistError.format(lineNumber) }
                let name = String(line.dropFirst(3)).trimmingCharacters(in: .whitespaces)
                guard !name.isEmpty else { throw ChecklistError.format(lineNumber) }
                usesTopics = true
                topicOccurrences[name, default: 0] += 1
                let key = "\(digest(name))/\(topicOccurrences[name]!)"
                sections.append(ChecklistSection(id: key, name: name, entries: []))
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
        guard let title else { throw ChecklistError.format(1) }
        return Checklist(title: title, sections: sections, usesTopics: usesTopics)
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
        case .format(let line): return "Invalid checklist at line \(line). Use # title, ## topics, and - items."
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
