import Foundation

enum ChecklistInfoFormatter {
    private static let bold = try! NSRegularExpression(pattern: #"\*\*(.+?)\*\*"#)

    static func format(_ source: String) -> AttributedString {
        let text = source.replacingOccurrences(of: #"[ \t\r\n\f]+"#, with: " ",
                                               options: .regularExpression)
            .trimmingCharacters(in: CharacterSet(charactersIn: " "))
            .replacingOccurrences(of: " *<br> *", with: "<br>", options: .regularExpression)

        var result = AttributedString()
        var offset = text.startIndex
        let range = NSRange(text.startIndex..<text.endIndex, in: text)
        for match in bold.matches(in: text, range: range) {
            guard let full = Range(match.range, in: text),
                  let body = Range(match.range(at: 1), in: text) else { continue }
            result.append(AttributedString(expandMarkers(text[offset..<full.lowerBound])))
            var emphasized = AttributedString(expandMarkers(text[body]))
            emphasized.inlinePresentationIntent = .stronglyEmphasized
            result.append(emphasized)
            offset = full.upperBound
        }
        result.append(AttributedString(expandMarkers(text[offset...])))
        return result
    }

    private static func expandMarkers(_ text: Substring) -> String {
        String(text).replacingOccurrences(of: "<br>", with: "\n")
            .replacingOccurrences(of: "&nbsp;", with: "\u{00A0}")
    }
}
