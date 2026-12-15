import AVFoundation
import AudioToolbox
import Foundation
import Speech
import UserNotifications

/// Escucha el micrófono (también con el iPhone bloqueado, gracias al modo de audio en segundo plano)
/// y hace sonar la sirena cuando oye la frase configurada.
final class Listener: NSObject, ObservableObject, UNUserNotificationCenterDelegate {
    enum State { case off, listening, alarm, paused, error }

    @Published var state: State = .off
    @Published var heard = ""
    @Published var message = ""
    @Published var engineInfo = ""
    @Published var log: [String] = UserDefaults.standard.stringArray(forKey: "log") ?? []
    @Published var phrases: String = UserDefaults.standard.string(forKey: "phrases") ?? "base cinco cinco" {
        didSet { UserDefaults.standard.set(phrases, forKey: "phrases") }
    }
    @Published var autoResume: Bool = UserDefaults.standard.bool(forKey: "auto") {
        didSet { UserDefaults.standard.set(autoResume, forKey: "auto") }
    }

    private let engine = AVAudioEngine()
    private var recognizer: SFSpeechRecognizer?
    private var request: SFSpeechAudioBufferRecognitionRequest?
    private var task: SFSpeechRecognitionTask?
    private var generation = 0
    private var restartTimer: Timer?
    private var vibrateTimer: Timer?
    private var player: AVAudioPlayer?
    private var testing = false
    private let requestLock = NSLock()

    override init() {
        super.init()
        let center = UNUserNotificationCenter.current()
        center.delegate = self
        let stop = UNNotificationAction(identifier: "STOP", title: "Apagar alarma", options: [])
        center.setNotificationCategories([UNNotificationCategory(identifier: "ALARM", actions: [stop], intentIdentifiers: [], options: [])])
        let nc = NotificationCenter.default
        nc.addObserver(self, selector: #selector(onInterruption(_:)), name: AVAudioSession.interruptionNotification, object: nil)
        nc.addObserver(self, selector: #selector(onEngineChange(_:)), name: .AVAudioEngineConfigurationChange, object: engine)
        nc.addObserver(self, selector: #selector(onMediaReset(_:)), name: AVAudioSession.mediaServicesWereResetNotification, object: nil)
    }

    // MARK: - Botón principal

    func mainAction() {
        switch state {
        case .off, .error: start()
        case .listening: stop()
        case .alarm: dismissAlarm()
        case .paused:
            state = .listening
            startTask()
        }
    }

    // MARK: - Arranque

    func start() {
        message = ""
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) { _, _ in }
        SFSpeechRecognizer.requestAuthorization { auth in
            DispatchQueue.main.async {
                guard auth == .authorized else {
                    self.fail("Falta el permiso de reconocimiento de voz. Actívalo en Ajustes > Alerta despacho.")
                    return
                }
                AVAudioSession.sharedInstance().requestRecordPermission { ok in
                    DispatchQueue.main.async {
                        guard ok else {
                            self.fail("Falta el permiso de micrófono. Actívalo en Ajustes > Alerta despacho.")
                            return
                        }
                        self.beginAudio()
                    }
                }
            }
        }
    }

    private func pickRecognizer() -> SFSpeechRecognizer? {
        var fallback: SFSpeechRecognizer?
        for id in ["es-CL", "es-US", "es-MX", "es-ES", "es-419"] {
            guard let r = SFSpeechRecognizer(locale: Locale(identifier: id)) else { continue }
            if r.supportsOnDeviceRecognition {
                engineInfo = "Voz: \(id), sin internet"
                return r
            }
            if fallback == nil {
                fallback = r
                engineInfo = "Voz: \(id), con internet"
            }
        }
        return fallback
    }

    private func beginAudio() {
        guard let r = pickRecognizer() else {
            fail("Este iPhone no tiene reconocimiento de voz en español.")
            return
        }
        recognizer = r
        do {
            let s = AVAudioSession.sharedInstance()
            try s.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker, .allowBluetooth])
            try s.setActive(true)
            try startEngine()
        } catch {
            fail("No se pudo abrir el micrófono: \(error.localizedDescription)")
            return
        }
        state = .listening
        startTask()
        restartTimer?.invalidate()
        // Apple corta cada reconocimiento cerca del minuto: lo renovamos cada 50 s.
        restartTimer = Timer.scheduledTimer(withTimeInterval: 50, repeats: true) { [weak self] _ in
            guard let self, self.state == .listening || self.state == .paused else { return }
            self.startTask()
        }
    }

    private func startEngine() throws {
        let input = engine.inputNode
        input.removeTap(onBus: 0)
        let format = input.outputFormat(forBus: 0)
        input.installTap(onBus: 0, bufferSize: 2048, format: format) { [weak self] buffer, _ in
            guard let self else { return }
            self.requestLock.lock()
            let req = self.request
            self.requestLock.unlock()
            req?.append(buffer)
        }
        engine.prepare()
        try engine.start()
    }

    private func startTask() {
        guard let recognizer else { return }
        generation += 1
        let gen = generation
        task?.cancel()
        request?.endAudio()

        let req = SFSpeechAudioBufferRecognitionRequest()
        req.shouldReportPartialResults = true
        req.taskHint = .search
        if recognizer.supportsOnDeviceRecognition { req.requiresOnDeviceRecognition = true }
        if #available(iOS 16, *) { req.addsPunctuation = false }
        requestLock.lock()
        request = req
        requestLock.unlock()

        task = recognizer.recognitionTask(with: req) { [weak self] result, error in
            DispatchQueue.main.async {
                guard let self, gen == self.generation else { return }
                if let result {
                    self.handle(result.bestTranscription.formattedString)
                    if result.isFinal { self.startTask() }
                } else if error != nil {
                    // Silencio largo o corte: se reinicia sola.
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
                        if gen == self.generation, self.state != .off { self.startTask() }
                    }
                }
            }
        }
    }

    private func handle(_ text: String) {
        guard !text.isEmpty else { return }
        heard = text
        guard state == .listening else { return }
        if Matcher.matches(text, phrases) { trigger(text) }
    }

    // MARK: - Alarma

    private func trigger(_ text: String) {
        state = .alarm
        let f = DateFormatter()
        f.dateFormat = "dd/MM HH:mm:ss"
        log.insert("\(f.string(from: Date())) — «\(text)»", at: 0)
        if log.count > 30 { log.removeLast(log.count - 30) }
        UserDefaults.standard.set(log, forKey: "log")
        startTask() // empieza de cero para que la misma frase no vuelva a disparar
        playSiren()
        notify(text)
    }

    func dismissAlarm() {
        stopSiren()
        UNUserNotificationCenter.current().removeAllDeliveredNotifications()
        guard state == .alarm else { return }
        state = autoResume ? .listening : .paused
        startTask()
    }

    func testAlarm() {
        guard state != .alarm, !testing else { return }
        testing = true
        if state == .off {
            try? AVAudioSession.sharedInstance().setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker])
            try? AVAudioSession.sharedInstance().setActive(true)
        }
        playSiren()
        DispatchQueue.main.asyncAfter(deadline: .now() + 3) {
            self.testing = false
            if self.state != .alarm { self.stopSiren() }
        }
    }

    private func playSiren() {
        guard player == nil, let url = Bundle.main.url(forResource: "siren", withExtension: "wav") else { return }
        do {
            let p = try AVAudioPlayer(contentsOf: url)
            p.numberOfLoops = -1
            p.volume = 1
            p.prepareToPlay()
            p.play()
            player = p
        } catch {
            message = "No se pudo reproducir la sirena."
        }
        vibrateTimer?.invalidate()
        AudioServicesPlaySystemSound(kSystemSoundID_Vibrate)
        vibrateTimer = Timer.scheduledTimer(withTimeInterval: 1.2, repeats: true) { _ in
            AudioServicesPlaySystemSound(kSystemSoundID_Vibrate)
        }
    }

    private func stopSiren() {
        player?.stop()
        player = nil
        vibrateTimer?.invalidate()
        vibrateTimer = nil
    }

    private func notify(_ text: String) {
        let c = UNMutableNotificationContent()
        c.title = "¡DESPACHO!"
        c.body = "Se oyó: «\(text)». Toca «Apagar alarma»."
        c.sound = .default
        c.categoryIdentifier = "ALARM"
        if #available(iOS 15.0, *) { c.interruptionLevel = .timeSensitive }
        let req = UNNotificationRequest(identifier: "alarm-\(Date().timeIntervalSince1970)", content: c, trigger: nil)
        UNUserNotificationCenter.current().add(req)
    }

    // MARK: - Apagar todo

    func stop() {
        restartTimer?.invalidate()
        restartTimer = nil
        generation += 1
        task?.cancel()
        task = nil
        requestLock.lock()
        request?.endAudio()
        request = nil
        requestLock.unlock()
        stopSiren()
        engine.stop()
        engine.inputNode.removeTap(onBus: 0)
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        state = .off
        heard = ""
    }

    private func fail(_ text: String) {
        message = text
        state = .error
    }

    // MARK: - Interrupciones (llamadas, Bluetooth, etc.)

    @objc private func onInterruption(_ n: Notification) {
        guard let raw = n.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
              let type = AVAudioSession.InterruptionType(rawValue: raw) else { return }
        if type == .ended {
            DispatchQueue.main.async { self.recoverAudio() }
        }
    }

    @objc private func onEngineChange(_ n: Notification) {
        DispatchQueue.main.async { self.recoverAudio() }
    }

    @objc private func onMediaReset(_ n: Notification) {
        DispatchQueue.main.async { self.recoverAudio() }
    }

    private func recoverAudio() {
        guard state != .off, state != .error else { return }
        do {
            try AVAudioSession.sharedInstance().setActive(true)
            if !engine.isRunning { try startEngine() }
            startTask()
            if state == .alarm, player == nil { playSiren() }
        } catch {
            message = "La escucha se cortó. Abre la app y toca «Activar escucha»."
        }
    }

    // MARK: - Notificaciones

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification,
                                withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        completionHandler([.banner, .list])
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
                                withCompletionHandler completionHandler: @escaping () -> Void) {
        DispatchQueue.main.async {
            self.dismissAlarm()
            completionHandler()
        }
    }
}
