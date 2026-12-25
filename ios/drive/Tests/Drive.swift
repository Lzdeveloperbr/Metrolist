import XCTest

/// Opens the installed app, walks through its pages and saves what it sees in OUT.
@MainActor
final class Drive: XCTestCase {
    private let app = XCUIApplication(bundleIdentifier: "com.lzdeveloper.lanfy")
    private let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")
    private let out = URL(fileURLWithPath: ProcessInfo.processInfo.environment["OUT"] ?? NSTemporaryDirectory())
    private let start = Date()
    private var count = 0

    private func log(_ text: String) {
        let line = String(format: "[%6.1f] ", Date().timeIntervalSince(start)) + text + "\n"
        print("DRIVE " + line, terminator: "")
        let url = out.appendingPathComponent("drive.txt")
        if let handle = try? FileHandle(forWritingTo: url) {
            handle.seekToEndOfFile()
            handle.write(Data(line.utf8))
            try? handle.close()
        } else {
            try? Data(line.utf8).write(to: url)
        }
    }

    private func shot(_ name: String) {
        count += 1
        let file = String(format: "%02d_%@.png", count, name)
        try? XCUIScreen.main.screenshot().pngRepresentation.write(to: out.appendingPathComponent(file))
        log("shot \(file) state=\(app.state.rawValue)")
    }

    private func tree(_ name: String) {
        try? app.debugDescription.write(to: out.appendingPathComponent("tree_\(name).txt"), atomically: true, encoding: .utf8)
    }

    private func pause(_ seconds: TimeInterval) { Thread.sleep(forTimeInterval: seconds) }

    private func find(_ labels: [String], contains: Bool) -> CGRect? {
        for label in labels {
            let predicate = NSPredicate(format: contains ? "label CONTAINS[c] %@" : "label ==[c] %@", label)
            let query = app.descendants(matching: .any).matching(predicate)
            for index in stride(from: query.count - 1, through: 0, by: -1) {
                let candidate = query.element(boundBy: index)
                guard candidate.exists else { continue }
                let frame = candidate.frame
                if frame.width > 0, frame.height > 0, frame.midY > 0, frame.midY < app.frame.height { return frame }
            }
        }
        return nil
    }

    private func press(_ x: CGFloat, _ y: CGFloat) {
        app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: x, dy: y)).tap()
    }

    @discardableResult
    private func tap(_ labels: String..., contains: Bool = false, tries: Int = 4, wait: TimeInterval = 2.5) -> Bool {
        for _ in 0..<tries {
            if let frame = find(labels, contains: contains) {
                press(frame.midX, frame.midY)
                log("tap \(labels[0]) \(Int(frame.midX)) \(Int(frame.midY))")
                pause(wait)
                return true
            }
            pause(1.5)
        }
        log("NOT FOUND \(labels)")
        return false
    }

    private func alerts() {
        for _ in 0..<3 {
            for label in ["Permitir", "Allow", "OK"] where springboard.buttons[label].exists {
                log("alert \(springboard.alerts.firstMatch.label)")
                shot("aviso_do_iphone")
                springboard.buttons[label].tap()
                pause(1.5)
            }
        }
    }

    private func write(_ text: String) {
        if app.keyboards.firstMatch.waitForExistence(timeout: 5) {
            app.typeText(text)
            log("typed \(text)")
        } else {
            log("NO KEYBOARD")
        }
    }

    private func back() {
        if !tap("Voltar", "Fechar", tries: 1, wait: 1.5) { app.swipeRight(); pause(1.5) }
    }

    func testDrive() {
        continueAfterFailure = true
        app.launch()
        pause(12)
        alerts()
        shot("abertura"); tree("abertura")
        if tap("Iniciar configuração", wait: 3) {
            shot("configuracao"); tree("configuracao")
            tap("Finalizar", wait: 12)
        }
        alerts()
        shot("inicio"); tree("inicio")
        app.swipeUp(); pause(3); shot("inicio_2")
        app.swipeDown(); app.swipeDown(); pause(2)

        tap("Pesquisar", wait: 4); shot("pesquisar"); tree("pesquisar")
        if !app.keyboards.firstMatch.exists { press(app.frame.width * 0.45, 90); pause(2) }
        write("evidencias chitaozinho"); pause(4); shot("sugestoes"); tree("sugestoes")
        write("\n"); pause(8); shot("resultados"); tree("resultados")
        if tap("Evidências", contains: true, wait: 12) { shot("tocando"); tree("tocando") }
        alerts()
        if tap("Evidências", contains: true, tries: 1, wait: 4) { shot("player"); tree("player") }
        app.swipeDown(); pause(2)

        tap("Biblioteca", wait: 5); shot("biblioteca"); tree("biblioteca")
        if tap("Nova playlist", "Criar playlist", wait: 3) { shot("nova_playlist"); tree("nova_playlist"); back() }

        tap("Início", wait: 3)
        if tap("Conta", "Perfil", wait: 3) {
            shot("perfil"); tree("perfil")
            if tap("Configurações", wait: 4) {
                shot("configuracoes"); tree("configuracoes")
                if tap("Aparência", contains: true, wait: 4) { shot("aparencia"); back() }
                app.swipeUp(); pause(2); shot("configuracoes_2"); tree("configuracoes_2")
                if tap("Sobre", contains: true, wait: 4) { shot("sobre"); tree("sobre") }
            }
        }

        app.terminate(); pause(2)
        app.launch(); pause(10); shot("reaberto"); tree("reaberto")
        XCUIDevice.shared.press(.home); pause(3); shot("tela_do_iphone")
        springboard.swipeLeft(); pause(2); shot("tela_do_iphone_2")
        log("done")
    }
}
