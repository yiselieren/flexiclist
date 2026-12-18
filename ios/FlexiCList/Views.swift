import SwiftUI
import UniformTypeIdentifiers
import CoreTransferable

private extension UTType {
    static let checklistMarkdown = UTType(importedAs: "net.daringfireball.markdown", conformingTo: .plainText)
}

private struct MarkdownShare: Transferable {
    let title: String
    let text: String

    static var transferRepresentation: some TransferRepresentation {
        DataRepresentation(exportedContentType: .checklistMarkdown) { value in
            Data(value.text.utf8)
        }
        .suggestedFileName { safeFilename($0.title) + ".md" }
    }
}

private struct MarkdownFile: FileDocument {
    static var readableContentTypes: [UTType] { [.checklistMarkdown, .plainText] }
    var text: String

    init(text: String) { self.text = text }

    init(configuration: ReadConfiguration) throws {
        guard let data = configuration.file.regularFileContents,
              let text = String(data: data, encoding: .utf8) else {
            throw CocoaError(.fileReadInapplicableStringEncoding)
        }
        self.text = text
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: Data(text.utf8))
    }
}

private struct EditorDraft: Identifiable {
    let id = UUID()
    let recordID: UUID?
    let markdown: String
}

private struct RunnerSelection: Identifiable {
    let recordID: UUID
    let sectionID: String
    var startItemID: String? = nil
    var id: String { recordID.uuidString + sectionID + (startItemID ?? "") }
}

struct LibraryView: View {
    @ObservedObject var store: ChecklistStore
    @State private var editor: EditorDraft?
    @State private var runner: RunnerSelection?
    @State private var showImporter = false
    @State private var showURLImport = false
    @State private var showSettings = false
    @State private var showHelp = false
    @State private var showAbout = false
    @State private var infoRecord: ChecklistRecord?
    @State private var pendingDelete: ChecklistRecord?
    @State private var exportFile: MarkdownFile?
    @State private var exportName = "Checklist.md"
    @State private var showExporter = false
    @AppStorage("showTopicCounts") private var showCounts = true
    @AppStorage("listBackground") private var listBackground = OriginalAppearance.listBackground
    @AppStorage("passedColor") private var passedColor = OriginalAppearance.passedColor

    var body: some View {
        NavigationStack {
            List {
                if store.isLoading {
                    ProgressView("Loading checklists…")
                } else if store.records.isEmpty {
                    ContentUnavailableView("No checklists", systemImage: "checklist",
                                           description: Text("Create a checklist or import a Markdown file."))
                }
                ForEach(store.records) { record in
                    HStack {
                        if record.checklist.usesTopics {
                            NavigationLink {
                                TopicListView(store: store, recordID: record.id)
                            } label: {
                                checklistLabel(record)
                            }
                        } else {
                            Button {
                                runner = RunnerSelection(recordID: record.id,
                                                         sectionID: record.checklist.sections.first?.id ?? "flat")
                            } label: {
                                checklistLabel(record)
                            }
                            .buttonStyle(.plain)
                        }
                        Menu {
                            Button("Info", systemImage: "info.circle") {
                                infoRecord = record
                            }
                            Button("Edit", systemImage: "pencil") {
                                editor = EditorDraft(recordID: record.id, markdown: record.checklist.markdown)
                            }
                            .accessibilityIdentifier("editChecklist")
                            Button("Save as Markdown", systemImage: "square.and.arrow.down") {
                                exportFile = MarkdownFile(text: record.checklist.markdown)
                                exportName = safeFilename(record.checklist.title) + ".md"
                                showExporter = true
                            }
                            ShareLink(item: MarkdownShare(title: record.checklist.title,
                                                         text: record.checklist.markdown),
                                      preview: SharePreview(record.checklist.title)) {
                                Label("Share Markdown", systemImage: "square.and.arrow.up")
                            }
                            Button("Delete", systemImage: "trash", role: .destructive) {
                                pendingDelete = record
                            }
                        } label: {
                            Image(systemName: "ellipsis.circle")
                                .foregroundStyle(contrastingText(listBackground))
                                .frame(minWidth: 44, minHeight: 44)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(.borderless)
                        .accessibilityLabel("Actions for \(record.checklist.title)")
                    }
                    .listRowBackground(paletteColor(listBackground, fallback: OriginalAppearance.color(0x008080)))
                    .listRowSeparatorTint(.white)
                }
                .onMove { source, destination in
                    Task { await perform { try await store.move(from: source, to: destination) } }
                }
            }
            .listStyle(.plain)
            .scrollContentBackground(.hidden)
            .background(paletteColor(listBackground, fallback: OriginalAppearance.color(0x008080)))
            .accessibilityIdentifier("checklistLibrary")
            .navigationTitle("FlexiCList")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(OriginalAppearance.toolbar, for: .navigationBar)
            .toolbarBackground(.visible, for: .navigationBar)
            .toolbarColorScheme(.dark, for: .navigationBar)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Text("FlexiCList").font(.headline).foregroundStyle(OriginalAppearance.title)
                }
                ToolbarItem(placement: .topBarLeading) { EditButton().tint(.white) }
                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        Button("Create checklist", systemImage: "plus") {
                            editor = EditorDraft(recordID: nil, markdown: "# New checklist\n\n## Topic\n\n- Description - Action\n")
                        }
                        Button("Import file", systemImage: "doc.badge.plus") { showImporter = true }
                        Button("Import from URL", systemImage: "link") { showURLImport = true }
                        Divider()
                        Button("Settings", systemImage: "gearshape") { showSettings = true }
                        Button("Help", systemImage: "questionmark.circle") { showHelp = true }
                        Button("About", systemImage: "info.circle") { showAbout = true }
                    } label: {
                        Image(systemName: "plus.circle")
                            .foregroundStyle(.white)
                    }
                    .accessibilityLabel("Checklist menu")
                    .accessibilityIdentifier("checklistMenu")
                }
            }
            .sheet(item: $editor) { MarkdownEditor(store: store, draft: $0) }
            .sheet(isPresented: $showURLImport) { URLImportView(store: store) }
            .sheet(isPresented: $showSettings) { SettingsView() }
            .sheet(isPresented: $showHelp) { HelpView() }
            .sheet(isPresented: $showAbout) { AboutView() }
            .sheet(item: $infoRecord) { record in
                let info = ChecklistInfoFormatter.format(record.checklist.info ?? "")
                NavigationStack {
                    ScrollView {
                        Text(info.characters.isEmpty ? AttributedString("No information provided.") : info)
                            .textSelection(.enabled)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding()
                    }
                    .navigationTitle(record.checklist.title)
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar { Button("Done") { infoRecord = nil } }
                }
            }
            .fullScreenCover(item: $runner) { selection in
                ItemRunnerView(store: store, selection: selection)
            }
            .fileImporter(isPresented: $showImporter, allowedContentTypes: [.plainText, .data]) { result in
                Task {
                    await perform {
                        let url = try result.get()
                        try await store.importFile(url)
                    }
                }
            }
            .fileExporter(isPresented: $showExporter, document: exportFile,
                          contentType: .checklistMarkdown, defaultFilename: exportName) { result in
                if case let .failure(error) = result { store.errorMessage = error.localizedDescription }
            }
            .confirmationDialog("Delete checklist?", isPresented: Binding(
                get: { pendingDelete != nil },
                set: { if !$0 { pendingDelete = nil } }
            ), titleVisibility: .visible) {
                if let record = pendingDelete {
                    Button("Delete \(record.checklist.title)", role: .destructive) {
                        Task { await perform { try await store.delete(id: record.id) } }
                    }
                }
                Button("Cancel", role: .cancel) { pendingDelete = nil }
            } message: {
                Text("This also deletes its saved progress.")
            }
            .alert("Could not complete operation", isPresented: Binding(
                get: { store.errorMessage != nil },
                set: { if !$0 { store.errorMessage = nil } }
            )) {
                Button("OK", role: .cancel) { store.errorMessage = nil }
            } message: {
                Text(store.errorMessage ?? "")
            }
        }
    }

    private func checklistLabel(_ record: ChecklistRecord) -> some View {
        VStack(alignment: .leading, spacing: 7) {
            Text(record.checklist.title).font(.headline).foregroundStyle(contrastingText(listBackground))
            ProgressView(value: Double(record.passedCount), total: Double(max(record.totalCount, 1)))
                .tint(paletteColor(passedColor, fallback: OriginalAppearance.color(0x40FF40)))
                .background(OriginalAppearance.progressTrack, in: Capsule())
                .accessibilityLabel("Checklist progress")
                .accessibilityValue("\(record.passedCount) of \(record.totalCount) passed")
            if showCounts {
                Text("\(record.passedCount) / \(record.totalCount) passed")
                    .font(.caption).foregroundStyle(listBackground == OriginalAppearance.listBackground
                                                   ? OriginalAppearance.progressTrack : contrastingText(listBackground))
            }
        }
        .padding(.vertical, 5)
    }

    @MainActor private func perform(_ operation: () async throws -> Void) async {
        do { try await operation() }
        catch { store.errorMessage = error.localizedDescription }
    }
}

private struct TopicListView: View {
    @ObservedObject var store: ChecklistStore
    let recordID: UUID
    var parentID: String? = nil
    @State private var runner: RunnerSelection?
    @State private var confirmReset = false
    @State private var errorMessage: String?
    @AppStorage("showTopicCounts") private var showCounts = true
    @AppStorage("uncheckedColor") private var uncheckedColor = OriginalAppearance.uncheckedColor
    @AppStorage("passedColor") private var passedColor = OriginalAppearance.passedColor
    @AppStorage("listBackground") private var listBackground = OriginalAppearance.listBackground

    private var record: ChecklistRecord? { store.records.first { $0.id == recordID } }
    private var parent: ChecklistSection? { record?.checklist.sections.first { $0.id == parentID } }

    var body: some View {
        Group {
            if let record {
                List {
                    if let parent {
                        ForEach(parent.entries) { entry in
                            Button {
                                runner = RunnerSelection(recordID: recordID, sectionID: parent.id, startItemID: entry.id)
                            } label: {
                                Text(entry.text)
                                    .foregroundStyle(contrastingText(record.checked.contains(entry.id) ? passedColor : uncheckedColor))
                                    .padding(.vertical, 5)
                            }
                            .accessibilityIdentifier("direct-item-\(entry.id)")
                            .listRowBackground(paletteColor(record.checked.contains(entry.id) ? passedColor : uncheckedColor,
                                                           fallback: .red))
                        }
                    }
                    ForEach(record.checklist.children(of: parentID)) { section in
                        topicRow(section, record: record)
                    }
                }
                .listStyle(.plain)
                .scrollContentBackground(.hidden)
                .background(paletteColor(listBackground, fallback: OriginalAppearance.color(0x008080)))
                .navigationTitle(parent?.name ?? record.checklist.title)
                .toolbarBackground(OriginalAppearance.toolbar, for: .navigationBar)
                .toolbarBackground(.visible, for: .navigationBar)
                .toolbarColorScheme(.dark, for: .navigationBar)
                .toolbar {
                    Button("Reset all", systemImage: "arrow.counterclockwise") { confirmReset = true }
                        .tint(.white)
                }
            } else {
                ContentUnavailableView("Checklist unavailable", systemImage: "doc.questionmark")
            }
        }
        .fullScreenCover(item: $runner) { ItemRunnerView(store: store, selection: $0) }
        .confirmationDialog("Reset all progress?", isPresented: $confirmReset, titleVisibility: .visible) {
            Button("Reset all", role: .destructive) {
                Task {
                    do { try await store.reset(id: recordID) }
                    catch { errorMessage = error.localizedDescription }
                }
            }
            .accessibilityIdentifier("confirmReset")
        }
        .errorAlert($errorMessage)
    }

    private func topicLabel(_ section: ChecklistSection, passed: Int, total: Int) -> some View {
        TopicRowLabel(section: section, passed: passed, total: total, showCounts: showCounts,
                      textColor: contrastingText(passed > 0 ? passedColor : uncheckedColor))
    }

    private func topicRow(_ section: ChecklistSection, record: ChecklistRecord) -> some View {
        let entries = record.checklist.entries(in: section.id)
        let passed = entries.filter { record.checked.contains($0.id) }.count
        return Group {
            if record.checklist.children(of: section.id).isEmpty {
                Button {
                    runner = RunnerSelection(recordID: recordID, sectionID: section.id)
                } label: { topicLabel(section, passed: passed, total: entries.count) }
            } else {
                NavigationLink {
                    TopicListView(store: store, recordID: recordID, parentID: section.id)
                } label: { topicLabel(section, passed: passed, total: entries.count) }
            }
        }
        .accessibilityIdentifier("topic-\(section.id)")
        .disabled(entries.isEmpty)
        .listRowBackground(GeometryReader { geometry in
            ZStack(alignment: .leading) {
                paletteColor(uncheckedColor, fallback: .red)
                paletteColor(passedColor, fallback: .green)
                    .frame(width: geometry.size.width * CGFloat(passed) / CGFloat(max(entries.count, 1)))
            }
            .environment(\.layoutDirection, .leftToRight)
        })
    }
}

private struct TopicRowLabel: View {
    let section: ChecklistSection
    let passed: Int
    let total: Int
    let showCounts: Bool
    let textColor: Color

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 8) {
                Text(section.name).foregroundStyle(textColor)
            }
            if showCounts {
                Text("\(passed)/\(total)")
                    .font(.caption.monospacedDigit()).foregroundStyle(.white)
                    .padding(.horizontal, 8).padding(.vertical, 3)
                    .background(OriginalAppearance.progressTrack, in: Capsule())
            }
            Image(systemName: "chevron.right").font(.caption).foregroundStyle(textColor)
        }
        .padding(.vertical, 5)
    }
}

private struct ItemRunnerView: View {
    @ObservedObject var store: ChecklistStore
    let selection: RunnerSelection
    @Environment(\.dismiss) private var dismiss
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @State private var index = 0
    @State private var started = false
    @State private var busy = false
    @State private var confirmReset = false
    @State private var errorMessage: String?
    @AppStorage("itemFontSize") private var fontSize = 40.0
    @AppStorage("itemBackground") private var background = OriginalAppearance.itemBackground
    @AppStorage("descriptionColor") private var descriptionColor = OriginalAppearance.descriptionColor
    @AppStorage("actionColor") private var actionColor = OriginalAppearance.actionColor
    @AppStorage("passedColor") private var passedColor = OriginalAppearance.passedColor
    @AppStorage("swapRTLNavigation") private var swapRTLNavigation = true
    @ScaledMetric(relativeTo: .largeTitle) private var textScale = 1.0

    private var record: ChecklistRecord? { store.records.first { $0.id == selection.recordID } }
    private var section: ChecklistSection? {
        record?.checklist.sections.first { $0.id == selection.sectionID }
    }
    private var entries: [ChecklistEntry] { section?.entries ?? [] }
    private var current: ChecklistEntry? { entries.indices.contains(index) ? entries[index] : nil }

    var body: some View {
        NavigationStack {
            Group {
                if let item = current, let record {
                    VStack(spacing: 16) {
                        Text("\(index + 1) / \(entries.count)")
                            .font(.headline.monospacedDigit()).foregroundStyle(.black)
                            .padding(.horizontal, 12).padding(.vertical, 6)
                            .background(.white, in: RoundedRectangle(cornerRadius: 6))
                        ScrollView {
                            Button {
                                markPassed(item)
                            } label: {
                                VStack(spacing: 24) {
                                    Text(item.description)
                                        .foregroundStyle(paletteColor(descriptionColor, fallback: .cyan))
                                    if !item.action.isEmpty {
                                        Text(item.action)
                                            .foregroundStyle(paletteColor(actionColor, fallback: .yellow))
                                            .fontWeight(.semibold)
                                    }
                                    if !record.checked.contains(item.id) {
                                        Text("Tap the item to mark it passed")
                                            .font(.footnote).foregroundStyle(contrastingText(background))
                                    }
                                }
                                .font(.system(size: fontSize * textScale, weight: .medium))
                                .multilineTextAlignment(.center)
                                .frame(maxWidth: .infinity, minHeight: 240)
                                .padding(24)
                                .background(paletteColor(background, fallback: OriginalAppearance.color(0x404080)))
                                .clipShape(RoundedRectangle(cornerRadius: 20))
                                .overlay {
                                    RoundedRectangle(cornerRadius: 20)
                                        .stroke(record.checked.contains(item.id)
                                                ? OriginalAppearance.passedBorder : OriginalAppearance.uncheckedBorder, lineWidth: 4)
                                }
                                .padding(4)
                            }
                            .buttonStyle(.plain)
                            .accessibilityIdentifier("markPassed")
                            .accessibilityHint("Mark passed and open the next unchecked item")
                            .environment(\.layoutDirection, isRTL(item.text) ? .rightToLeft : .leftToRight)
                        }
                        if record.checked.contains(item.id) {
                            Button {
                                changeChecked(item, checked: false, advance: true)
                            } label: {
                                Label("Passed (tap to uncheck)", systemImage: "checkmark.circle.fill")
                                    .frame(maxWidth: .infinity)
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(OriginalAppearance.passedBorder)
                            .foregroundStyle(.white)
                        }
                        HStack(spacing: 20) {
                            Button {
                                if index > 0 { index -= 1 } else { dismiss() }
                            } label: { navigationLabel("Back", image: "chevron.left") }
                                .accessibilityLabel("Back")
                                .frame(maxWidth: .infinity)
                            Button { forward() } label: { navigationLabel("Forward", image: "chevron.right") }
                                .accessibilityLabel("Forward")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(OriginalAppearance.navigationBackground)
                        .foregroundStyle(OriginalAppearance.navigationText)
                        .controlSize(.large)
                        .environment(\.layoutDirection,
                                     swapRTLNavigation && isRTL(item.text) ? .rightToLeft : .leftToRight)
                    }
                    .padding()
                    .disabled(busy)
                    .navigationTitle(section?.name ?? record.checklist.title)
                    .navigationBarTitleDisplayMode(.inline)
                } else {
                    ContentUnavailableView("No items", systemImage: "checklist")
                }
            }
            .background(paletteColor(background, fallback: OriginalAppearance.color(0x404080)).ignoresSafeArea())
            .toolbarBackground(paletteColor(background, fallback: OriginalAppearance.color(0x404080)), for: .navigationBar)
            .toolbarBackground(.visible, for: .navigationBar)
            .toolbarColorScheme(.dark, for: .navigationBar)
            .tint(OriginalAppearance.color(0x00FFFF))
            .toolbar {
                ToolbarItem(placement: .topBarLeading) { Button("Done") { dismiss() } }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Reset", systemImage: "arrow.counterclockwise") { confirmReset = true }
                        .disabled(busy)
                }
            }
            .onAppear {
                guard !started else { return }
                started = true
                index = entries.firstIndex { $0.id == selection.startItemID }
                    ?? entries.firstIndex { !(record?.checked.contains($0.id) ?? false) } ?? 0
            }
            .confirmationDialog("Reset the whole checklist?", isPresented: $confirmReset,
                                titleVisibility: .visible) {
                Button("Reset all", role: .destructive) {
                    busy = true
                    Task {
                        defer { busy = false }
                        do {
                            try await store.reset(id: selection.recordID)
                            index = 0
                        } catch { errorMessage = error.localizedDescription }
                    }
                }
            }
            .errorAlert($errorMessage)
        }
        .interactiveDismissDisabled(busy)
    }

    private func forward() {
        if index + 1 < entries.count { index += 1 }
        else { dismiss() }
    }

    @ViewBuilder private func navigationLabel(_ title: String, image: String) -> some View {
        if dynamicTypeSize.isAccessibilitySize {
            Image(systemName: image)
        } else {
            Label(title, systemImage: image).lineLimit(1)
        }
    }

    private func markPassed(_ item: ChecklistEntry) {
        busy = true
        Task {
            defer { busy = false }
            do {
                try await store.setChecked(recordID: selection.recordID, key: item.id, checked: true)
                let checked = record?.checked ?? []
                let next = (1...entries.count).map { (index + $0) % entries.count }
                    .first { !checked.contains(entries[$0].id) }
                if let next { index = next }
                else { dismiss() }
            } catch { errorMessage = error.localizedDescription }
        }
    }

    private func changeChecked(_ item: ChecklistEntry, checked: Bool, advance: Bool) {
        busy = true
        Task {
            defer { busy = false }
            do {
                try await store.setChecked(recordID: selection.recordID, key: item.id, checked: checked)
                if advance { forward() }
            } catch { errorMessage = error.localizedDescription }
        }
    }
}

private struct MarkdownEditor: View {
    @ObservedObject var store: ChecklistStore
    let draft: EditorDraft
    @Environment(\.dismiss) private var dismiss
    @State private var markdown: String
    @State private var busy = false
    @State private var errorMessage: String?
    @State private var confirmDiscard = false

    init(store: ChecklistStore, draft: EditorDraft) {
        self.store = store
        self.draft = draft
        _markdown = State(initialValue: draft.markdown)
    }

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 8) {
                Text("Use # Title, ## Topics, ### to ###### subtopics, and - Description - Action items.")
                    .font(.footnote).foregroundStyle(.secondary).padding(.horizontal)
                TextEditor(text: $markdown)
                    .font(.system(.body, design: .monospaced))
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.sentences)
                    .accessibilityLabel("Checklist Markdown")
                    .accessibilityIdentifier("markdownEditor")
                    .padding(.horizontal, 8)
            }
            .background(.white)
            .navigationTitle(draft.recordID == nil ? "New checklist" : "Edit checklist")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(OriginalAppearance.editorTitle, for: .navigationBar)
            .toolbarBackground(.visible, for: .navigationBar)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Text(draft.recordID == nil ? "New checklist" : "Edit checklist")
                        .font(.headline).foregroundStyle(OriginalAppearance.color(0x00FFFF))
                }
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        if markdown == draft.markdown { dismiss() }
                        else { confirmDiscard = true }
                    }
                    .buttonStyle(.borderedProminent).tint(OriginalAppearance.editorCancel)
                    .foregroundStyle(.black)
                    .disabled(busy)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(busy ? "Saving…" : "Save") { save() }
                        .buttonStyle(.borderedProminent).tint(OriginalAppearance.editorSave)
                        .foregroundStyle(.black)
                        .disabled(busy || markdown.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
            .confirmationDialog("Discard changes?", isPresented: $confirmDiscard, titleVisibility: .visible) {
                Button("Discard", role: .destructive) { dismiss() }
            }
            .errorAlert($errorMessage)
            .interactiveDismissDisabled(markdown != draft.markdown || busy)
        }
    }

    private func save() {
        busy = true
        Task {
            defer { busy = false }
            do {
                if let id = draft.recordID { try await store.update(id: id, markdown: markdown) }
                else { try await store.add(markdown: markdown) }
                dismiss()
            } catch { errorMessage = error.localizedDescription }
        }
    }
}

private struct URLImportView: View {
    @ObservedObject var store: ChecklistStore
    @Environment(\.dismiss) private var dismiss
    @State private var address = ""
    @State private var busy = false
    @State private var errorMessage: String?

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("https://example.com/checklist.md", text: $address)
                        .keyboardType(.URL).textContentType(.URL)
                        .textInputAutocapitalization(.never).autocorrectionDisabled()
                        .accessibilityLabel("Checklist URL")
                } footer: {
                    Text("Enter a direct HTTPS link to a UTF-8 Markdown file, up to 1 MiB. For GitHub, use the Raw link.")
                }
                if busy { ProgressView("Downloading…") }
            }
            .navigationTitle("Import from URL")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }.disabled(busy)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Import") {
                        busy = true
                        Task {
                            defer { busy = false }
                            do {
                                try await store.importURL(address)
                                dismiss()
                            } catch { errorMessage = error.localizedDescription }
                        }
                    }
                    .disabled(busy || address.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
            .interactiveDismissDisabled(busy)
            .errorAlert($errorMessage)
        }
    }
}

private struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @AppStorage("showTopicCounts") private var showCounts = true
    @AppStorage("swapRTLNavigation") private var swapRTLNavigation = true
    @AppStorage("itemFontSize") private var fontSize = 40.0
    @AppStorage("itemBackground") private var background = OriginalAppearance.itemBackground
    @AppStorage("descriptionColor") private var descriptionColor = OriginalAppearance.descriptionColor
    @AppStorage("actionColor") private var actionColor = OriginalAppearance.actionColor
    @AppStorage("listBackground") private var listBackground = OriginalAppearance.listBackground
    @AppStorage("uncheckedColor") private var uncheckedColor = OriginalAppearance.uncheckedColor
    @AppStorage("passedColor") private var passedColor = OriginalAppearance.passedColor
    @ScaledMetric(relativeTo: .largeTitle) private var textScale = 1.0

    var body: some View {
        NavigationStack {
            Form {
                Section("Lists") {
                    Toggle("Show item counts", isOn: $showCounts)
                    colorPicker("List background", selection: $listBackground,
                                fallback: Color(uiColor: .secondarySystemGroupedBackground))
                    colorPicker("Unchecked topic", selection: $uncheckedColor)
                    colorPicker("Passed", selection: $passedColor)
                }
                Section("Item screen") {
                    Toggle("Swap Back and Forward for RTL text", isOn: $swapRTLNavigation)
                    VStack(alignment: .leading) {
                        Text("Text size: \(Int(fontSize)) pt")
                        Slider(value: $fontSize, in: 24...72, step: 2)
                            .accessibilityLabel("Item text size")
                    }
                    colorPicker("Background", selection: $background, fallback: Color(uiColor: .systemBackground))
                    colorPicker("Description", selection: $descriptionColor)
                    colorPicker("Action", selection: $actionColor)
                }
                Section("Preview") {
                    VStack(spacing: 12) {
                        Text("Landing light").foregroundStyle(paletteColor(descriptionColor, fallback: .cyan))
                        Text("On").foregroundStyle(paletteColor(actionColor, fallback: .yellow))
                    }
                    .font(.system(size: fontSize * textScale))
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: .infinity)
                    .padding()
                    .background(paletteColor(background, fallback: OriginalAppearance.color(0x404080)))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }
                Section {
                    Button("Restore default appearance") {
                        fontSize = 40
                        background = OriginalAppearance.itemBackground
                        descriptionColor = OriginalAppearance.descriptionColor
                        actionColor = OriginalAppearance.actionColor
                        listBackground = OriginalAppearance.listBackground
                        uncheckedColor = OriginalAppearance.uncheckedColor
                        passedColor = OriginalAppearance.passedColor
                    }
                }
            }
            .navigationTitle("Settings")
            .toolbar { Button("Done") { dismiss() } }
        }
    }

    private func colorPicker(_ title: String, selection: Binding<String>, fallback: Color = .primary) -> some View {
        ColorPicker(title, selection: Binding(
            get: { paletteColor(selection.wrappedValue, fallback: fallback) },
            set: { color in
                let uiColor = UIColor(color)
                var red: CGFloat = 0
                var green: CGFloat = 0
                var blue: CGFloat = 0
                if uiColor.getRed(&red, green: &green, blue: &blue, alpha: nil) {
                    selection.wrappedValue = String(format: "#%02X%02X%02X", Int(red * 255), Int(green * 255), Int(blue * 255))
                }
            }
        ), supportsOpacity: false)
    }
}

private struct HelpView: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                Section("Using checklists") {
                    Text("Open a checklist, then a topic. Tap an item to mark it passed and move to the next unchecked item. Completing all items returns to the previous screen.")
                    Text("Back and Forward move without marking items. Tap Passed to uncheck an item and advance. Progress is saved on this device.")
                    Text("Use Edit on the main screen to reorder checklists. Each checklist’s actions menu contains Info, editing, Markdown export, sharing, and deletion.")
                }
                Section("Markdown format") {
                    Text("# Example checklist\n\n## Before start\n\n- Parking brake - Set\n- Documents - Check\n")
                        .font(.system(.body, design: .monospaced)).textSelection(.enabled)
                    Text("Use one # title. Either group all items under ## topics or put all items directly under the title. Add one # per subtopic level, up to ######, without skipping levels. A topic can contain both items and subtopics. The first space-hyphen-space separates the description and action. An action is optional.")
                    Text("For checklist info, add a line with `<!-- flexiclist-info` after the title. Write the notes on the following lines and end the block with `-->` on its own line.")
                    Text("Use `<br>` for a line break, `**bold**` for bold text, and `&nbsp;` for a nonbreaking space.")
                }
            }
            .navigationTitle("Help")
            .toolbar { Button("Done") { dismiss() } }
        }
    }
}

private struct AboutView: View {
    @Environment(\.dismiss) private var dismiss
    private var version: String {
        Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "Unknown"
    }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Text("Version \(version)")
                    Text("FlexiCList makes checklists easy to create, edit, and follow. Organize items into topics and work through them one at a time.")
                    Text("FlexiCList is free and open source.")
                }
                Section("Maintainer") {
                    Link("alexrez@gmail.com", destination: URL(string: "mailto:alexrez@gmail.com")!)
                }
                Section("Source code") {
                    Link("https://github.com/yiselieren/flexiclist",
                         destination: URL(string: "https://github.com/yiselieren/flexiclist")!)
                }
                Section("Privacy and licenses") {
                    NavigationLink("Privacy") { LegalTextView(title: "Privacy", name: "Privacy", extension: "md") }
                    NavigationLink("License") { LegalTextView(title: "License", name: "LICENSE", extension: nil) }
                    NavigationLink("Third-party notices") {
                        LegalTextView(title: "Third-party notices", name: "THIRD_PARTY_NOTICES", extension: "txt")
                    }
                }
            }
            .navigationTitle("About")
            .toolbar { Button("Done") { dismiss() } }
        }
    }
}

private struct LegalTextView: View {
    let title: String
    let name: String
    let `extension`: String?
    @State private var text = "Loading…"

    var body: some View {
        ScrollView {
            Text(text).font(.body).textSelection(.enabled)
                .frame(maxWidth: .infinity, alignment: .leading).padding()
        }
        .navigationTitle(title)
        .task {
            guard let url = Bundle.main.url(forResource: name, withExtension: `extension`) else {
                text = "This document is unavailable in this build."
                return
            }
            do {
                text = try await Task.detached {
                    try String(contentsOf: url, encoding: .utf8)
                }.value
            }
            catch { text = error.localizedDescription }
        }
    }
}

private extension View {
    func errorAlert(_ message: Binding<String?>) -> some View {
        alert("Could not complete operation", isPresented: Binding(
            get: { message.wrappedValue != nil },
            set: { if !$0 { message.wrappedValue = nil } }
        )) {
            Button("OK", role: .cancel) { message.wrappedValue = nil }
        } message: {
            Text(message.wrappedValue ?? "")
        }
    }
}

private func paletteColor(_ value: String, fallback: Color) -> Color {
    if value.hasPrefix("#"), value.count == 7, let rgb = UInt32(value.dropFirst(), radix: 16) {
        return Color(red: Double((rgb >> 16) & 255) / 255,
                     green: Double((rgb >> 8) & 255) / 255,
                     blue: Double(rgb & 255) / 255)
    }
    switch value {
    case "black": return .black
    case "white": return .white
    case "blue": return .blue
    case "green": return .green
    case "orange": return .orange
    case "red": return .red
    case "purple": return .purple
    case "gray": return .gray
    default: return fallback
    }
}

private func contrastingText(_ value: String) -> Color {
    let color = UIColor(paletteColor(value, fallback: OriginalAppearance.color(0x008080)))
    var red: CGFloat = 0
    var green: CGFloat = 0
    var blue: CGFloat = 0
    guard color.getRed(&red, green: &green, blue: &blue, alpha: nil) else { return .white }
    func linear(_ channel: CGFloat) -> Double {
        let value = Double(channel)
        return value <= 0.04045 ? value / 12.92 : pow((value + 0.055) / 1.055, 2.4)
    }
    let luminance = 0.2126 * linear(red) + 0.7152 * linear(green) + 0.0722 * linear(blue)
    return luminance > 0.179 ? .black : .white
}

private func safeFilename(_ title: String) -> String {
    let illegal = CharacterSet(charactersIn: "/\\:").union(.controlCharacters)
    let clean = title.components(separatedBy: illegal).joined(separator: "-").trimmingCharacters(in: .whitespacesAndNewlines)
    return String((clean.isEmpty ? "Checklist" : clean).prefix(100))
}

private func isRTL(_ text: String) -> Bool {
    // Ignore punctuation and digits: the first strong letter sets direction.
    for scalar in text.unicodeScalars where CharacterSet.letters.contains(scalar) {
        return (0x0590...0x08FF).contains(scalar.value)
            || (0xFB1D...0xFDFF).contains(scalar.value)
            || (0xFE70...0xFEFF).contains(scalar.value)
    }
    return false
}
