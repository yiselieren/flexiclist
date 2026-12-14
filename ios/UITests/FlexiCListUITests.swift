import XCTest

final class FlexiCListUITests: XCTestCase {
    override func setUpWithError() throws { continueAfterFailure = false }
    override func tearDownWithError() throws { XCUIDevice.shared.orientation = .portrait }

    @MainActor
    func testNestedTopicsMixedItemsCountsReloadAndReset() throws {
        let app = XCUIApplication()
        app.launch()
        XCTAssertTrue(app.buttons["checklistMenu"].waitForExistence(timeout: 15))
        app.buttons["checklistMenu"].tap()
        app.buttons["Create checklist"].tap()
        let editor = app.textViews["markdownEditor"]
        XCTAssertTrue(editor.waitForExistence(timeout: 5))
        let title = "Nested " + UUID().uuidString.prefix(6)
        replace(editor, with: "# \(title)\n## Before\n- Fuel - ON\n- Radio - SET\n### Cabin\n#### Doors\n- Door - CLOSED\n### Outside\n- Wheel - CHECK")
        app.buttons["Save"].tap()
        openChecklist(String(title), in: app)
        XCTAssertTrue(app.staticTexts["0/4"].waitForExistence(timeout: 5))
        app.staticTexts["Before"].tap()
        app.buttons["Radio - SET"].tap()
        XCTAssertTrue(app.staticTexts["Radio"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["2 / 2"].exists)
        app.buttons["markPassed"].tap()
        // Fuel is still unchecked, so marking Radio wraps to Fuel.
        XCTAssertTrue(app.staticTexts["Fuel"].waitForExistence(timeout: 5))
        app.buttons["Done"].tap()
        app.staticTexts["Cabin"].tap()
        app.staticTexts["Doors"].tap()
        XCTAssertTrue(app.staticTexts["Door"].waitForExistence(timeout: 5))
        app.buttons["markPassed"].tap()
        XCTAssertTrue(app.staticTexts["1/1"].waitForExistence(timeout: 5))
        captureScreen("Nested topic progress")
        app.navigationBars.buttons.firstMatch.tap()
        app.navigationBars.buttons.firstMatch.tap()
        XCTAssertTrue(app.staticTexts["2/4"].waitForExistence(timeout: 5))
        app.terminate()
        app.launch()
        openChecklist(String(title), in: app)
        XCTAssertTrue(app.staticTexts["2/4"].waitForExistence(timeout: 5))
        app.buttons["Reset all"].tap()
        app.buttons["confirmReset"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["0/4"].waitForExistence(timeout: 5))
    }

    @MainActor
    func testBundledHebrewAndLargeTextInLandscape() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityXXXL"]
        app.launch()
        let current = app.staticTexts["C172 (תהליכים רגילים)"]
        let checklist = current.waitForExistence(timeout: 3) ? current : app.staticTexts["Cessna 172 (עברית)"]
        XCTAssertTrue(checklist.waitForExistence(timeout: 15))
        checklist.tap()
        app.buttons.containing(.staticText, identifier: "לפני התנעה").firstMatch.tap()
        XCTAssertTrue(app.buttons["markPassed"].waitForExistence(timeout: 5))
        XCUIDevice.shared.orientation = .landscapeLeft
        let landscape = NSPredicate { _, _ in app.frame.width > app.frame.height }
        expectation(for: landscape, evaluatedWith: app)
        waitForExpectations(timeout: 5)
        // Window geometry changes before the system rotation animation finishes.
        Thread.sleep(forTimeInterval: 1)
        XCTAssertTrue(app.buttons["Done"].isHittable)
        XCTAssertTrue(app.buttons["markPassed"].isHittable)
        let attachment = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        attachment.name = "Hebrew item with accessibility text in landscape"
        attachment.lifetime = .keepAlways
        add(attachment)
        app.buttons["Done"].tap()
        XCUIDevice.shared.orientation = .portrait
    }

    @MainActor
    func testCreateCompleteReloadEditAndReset() throws {
        let app = XCUIApplication()
        app.launch()
        XCTAssertTrue(app.buttons["checklistMenu"].waitForExistence(timeout: 15))
        captureScreen("Library palette")
        let title = "Smoke " + UUID().uuidString.prefix(6)
        app.buttons["checklistMenu"].tap()
        app.buttons["Create checklist"].tap()
        let editor = app.textViews["markdownEditor"]
        XCTAssertTrue(editor.waitForExistence(timeout: 5))
        replace(editor, with: "# \(title)\n\n## Start\n\n- Fuel - ON\n")
        app.buttons["Save"].tap()
        openChecklist(String(title), in: app)
        captureScreen("Unchecked topic palette")
        app.buttons.containing(.staticText, identifier: "Start").firstMatch.tap()
        let pass = app.buttons["markPassed"]
        XCTAssertTrue(pass.waitForExistence(timeout: 5))
        pass.tap()
        XCTAssertTrue(app.staticTexts["1/1"].waitForExistence(timeout: 5))
        app.terminate()
        app.launch()
        openChecklist(String(title), in: app)
        XCTAssertTrue(app.staticTexts["1/1"].waitForExistence(timeout: 5))
        app.navigationBars.buttons.firstMatch.tap()
        let actions = app.buttons["Actions for \(title)"]
        captureScreen("Before checklist actions")
        reveal(actions, in: app)
        // Target the visible control; verify that its menu actually opens below.
        actions.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        app.buttons["editChecklist"].tap()
        XCTAssertTrue(editor.waitForExistence(timeout: 5))
        replace(editor, with: "# \(title)\n\n## Start\n\n- Fuel - ON\n- Radio - SET\n")
        app.buttons["Save"].tap()
        openChecklist(String(title), in: app)
        XCTAssertTrue(app.staticTexts["1/2"].waitForExistence(timeout: 5))
        app.buttons.containing(.staticText, identifier: "Start").firstMatch.tap()
        XCTAssertTrue(app.staticTexts["Radio"].waitForExistence(timeout: 5))
        captureScreen("Item palette")
        XCUIDevice.shared.orientation = .landscapeLeft
        XCTAssertTrue(pass.waitForExistence(timeout: 5))
        pass.tap()
        XCUIDevice.shared.orientation = .portrait
        XCTAssertTrue(app.staticTexts["2/2"].waitForExistence(timeout: 5))
        app.buttons["Reset all"].tap()
        app.buttons["confirmReset"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["0/2"].waitForExistence(timeout: 5))
    }

    @MainActor
    func testInvalidMarkdownKeepsEditorAndFlatListWorks() throws {
        let app = XCUIApplication()
        app.launch()
        app.buttons["checklistMenu"].tap()
        app.buttons["Create checklist"].tap()
        let editor = app.textViews["markdownEditor"]
        XCTAssertTrue(editor.waitForExistence(timeout: 5))
        replace(editor, with: "Invalid checklist")
        app.buttons["Save"].tap()
        XCTAssertTrue(app.alerts.firstMatch.waitForExistence(timeout: 5))
        app.alerts.buttons["OK"].tap()
        XCTAssertTrue(editor.exists)
        let title = "Flat " + UUID().uuidString.prefix(6)
        replace(editor, with: "# \(title)\n- Brake - CHECK\n")
        app.buttons["Save"].tap()
        openChecklist(String(title), in: app)
        XCTAssertTrue(app.buttons["markPassed"].waitForExistence(timeout: 5))
        app.buttons["markPassed"].tap()
        XCTAssertTrue(app.buttons["checklistMenu"].waitForExistence(timeout: 5))
    }

    @MainActor
    private func reveal(_ element: XCUIElement, in app: XCUIApplication) {
        let list = app.collectionViews.firstMatch
        for _ in 0..<12 {
            if element.exists {
                let visibleArea = list.frame.insetBy(dx: 0, dy: 44)
                if visibleArea.contains(element.frame) { return }
                if element.frame.minY < visibleArea.minY { list.swipeDown(); continue }
            }
            list.swipeUp()
        }
        captureScreen("Unavailable checklist action")
        XCTFail("The checklist action is not visible: \(element.frame), list: \(list.frame)")
    }

    @MainActor
    private func captureScreen(_ name: String) {
        let attachment = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }

    @MainActor
    private func openChecklist(_ title: String, in app: XCUIApplication) {
        let checklist = app.staticTexts[title]
        for _ in 0..<10 {
            if checklist.exists && checklist.isHittable { checklist.tap(); return }
            app.collectionViews.firstMatch.swipeUp()
        }
        XCTFail("Checklist is missing from the library: \(title)")
    }

    @MainActor
    private func replace(_ editor: XCUIElement, with text: String) {
        editor.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.9)).tap()
        let existing = editor.value as? String ?? ""
        // Move to the end before deleting the generated template or existing text.
        editor.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: existing.count + 1))
        editor.typeText(text)
        XCTAssertEqual(editor.value as? String, text)
    }
}
