import SwiftUI

@main
struct AlertaApp: App {
    @StateObject private var listener = Listener()

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(listener)
        }
    }
}

struct ContentView: View {
    @EnvironmentObject var l: Listener
    @State private var blink = false
    private let red = Color(red: 232 / 255, green: 37 / 255, blue: 26 / 255)
    private let green = Color(red: 11 / 255, green: 107 / 255, blue: 58 / 255)

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text("Alerta de despacho").font(.title2.bold())

                VStack(spacing: 8) {
                    Text(statusText)
                        .font(.system(size: 40, weight: .heavy))
                        .foregroundColor(l.state == .listening ? Color(red: 0.24, green: 0.81, blue: 0.49) : .white)
                    if !l.heard.isEmpty {
                        Text("«\(l.heard)»").font(.subheadline).foregroundColor(.white.opacity(0.8))
                            .multilineTextAlignment(.center).lineLimit(3)
                    }
                    if !l.engineInfo.isEmpty {
                        Text(l.engineInfo).font(.caption).foregroundColor(.white.opacity(0.6))
                    }
                }
                .frame(maxWidth: .infinity, minHeight: 220)
                .padding()
                .background(l.state == .alarm && blink ? red : Color.black)
                .cornerRadius(20)

                if !l.message.isEmpty {
                    Text(l.message).foregroundColor(.white).padding().frame(maxWidth: .infinity, alignment: .leading)
                        .background(red).cornerRadius(12)
                }

                Button(action: l.mainAction) {
                    Text(buttonText).font(.title2.bold()).frame(maxWidth: .infinity, minHeight: 72)
                }
                .foregroundColor(l.state == .alarm ? .black : .white)
                .background(buttonColor)
                .cornerRadius(16)

                Text("Frase que activa la alarma (varias separadas por coma)").font(.headline)
                TextField("base cinco cinco", text: $l.phrases)
                    .font(.title3)
                    .textFieldStyle(.roundedBorder)
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)
                Text("«base cinco cinco», «base 55» y «base cincuenta y cinco» cuentan como lo mismo.")
                    .font(.footnote).foregroundColor(.secondary)

                Toggle("Volver a escuchar sola al apagar la alarma", isOn: $l.autoResume)

                Button("Probar alarma (3 s)") { l.testAlarm() }
                    .frame(maxWidth: .infinity, minHeight: 52)
                    .background(Color.gray.opacity(0.25)).cornerRadius(12)

                Text("Con el iPhone bloqueado").font(.headline)
                Text("• Activa la escucha con la app abierta y luego bloquea el teléfono.\n• No cierres la app desde el selector de apps (deslizar hacia arriba): eso la detiene.\n• Sube el volumen: iOS no deja que la app lo suba sola.\n• Una llamada puede cortar la escucha; la app intenta retomarla sola.")
                    .font(.subheadline)

                Text("Detecciones").font(.headline)
                if l.log.isEmpty {
                    Text("Aún no hay ninguna.").foregroundColor(.secondary)
                } else {
                    ForEach(l.log, id: \.self) { Text($0).font(.subheadline) }
                }

                Text("Es un apoyo: no reemplaza la radio. Con mucho ruido o sirena puede no detectar la frase.")
                    .font(.footnote).foregroundColor(.secondary)
            }
            .padding()
        }
        .onReceive(Timer.publish(every: 0.5, on: .main, in: .common).autoconnect()) { _ in
            blink.toggle()
        }
    }

    private var statusText: String {
        switch l.state {
        case .off: return "Desactivada"
        case .listening: return "● Escuchando"
        case .alarm: return "¡DESPACHO!"
        case .paused: return "En pausa"
        case .error: return "Error"
        }
    }

    private var buttonText: String {
        switch l.state {
        case .off, .error: return "Activar escucha"
        case .listening: return "Desactivar"
        case .alarm: return "APAGAR ALARMA"
        case .paused: return "Activar escucha"
        }
    }

    private var buttonColor: Color {
        switch l.state {
        case .off, .error, .paused: return green
        case .listening: return red
        case .alarm: return .white
        }
    }
}
