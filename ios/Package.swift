// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "FlexiCListCore",
    platforms: [.macOS(.v13)],
    products: [.library(name: "FlexiCListCore", targets: ["FlexiCListCore"])],
    targets: [
        .target(name: "FlexiCListCore", path: "FlexiCList/Core"),
        .testTarget(name: "FlexiCListCoreTests", dependencies: ["FlexiCListCore"], path: "Tests")
    ]
)
