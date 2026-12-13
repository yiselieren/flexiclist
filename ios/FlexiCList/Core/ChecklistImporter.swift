import Foundation

enum ChecklistImporter {
    static func url(for text: String) throws -> URL {
        let address = text.trimmingCharacters(in: .whitespacesAndNewlines)
        let qualified = address.contains("://") ? address : "https://" + address
        guard let url = URL(string: qualified), url.scheme?.lowercased() == "https",
              let host = url.host, !host.isEmpty, url.user == nil, url.password == nil else {
            throw ChecklistError.httpsRequired
        }
        return url
    }

    /// Runs on the generic executor, including incremental byte processing.
    static func download(_ text: String) async throws -> String {
        let url = try url(for: text)
        let configuration = URLSessionConfiguration.ephemeral
        configuration.timeoutIntervalForRequest = 30
        configuration.timeoutIntervalForResource = 30
        let session = URLSession(configuration: configuration, delegate: HTTPSRedirects(), delegateQueue: nil)
        defer { session.invalidateAndCancel() }
        var request = URLRequest(url: url)
        request.setValue("text/markdown, text/plain;q=0.9", forHTTPHeaderField: "Accept")
        let (bytes, response) = try await session.bytes(for: request)
        guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode),
              response.url?.scheme?.lowercased() == "https" else { throw ChecklistError.invalidResponse }
        guard response.expectedContentLength <= Checklist.maximumBytes else { throw ChecklistError.tooLarge }
        var data = Data()
        for try await byte in bytes {
            try Task.checkCancellation()
            guard data.count < Checklist.maximumBytes else { throw ChecklistError.tooLarge }
            data.append(byte)
        }
        guard let text = String(data: data, encoding: .utf8) else { throw ChecklistError.invalidUTF8 }
        return text
    }
}

private final class HTTPSRedirects: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask,
                    willPerformHTTPRedirection response: HTTPURLResponse, newRequest request: URLRequest,
                    completionHandler: @escaping (URLRequest?) -> Void) {
        // Reject a downgrade before sending any request to the HTTP destination.
        let url = request.url
        completionHandler(url?.scheme?.lowercased() == "https" && url?.user == nil && url?.password == nil
                          ? request : nil)
    }
}
