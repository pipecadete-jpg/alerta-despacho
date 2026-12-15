import Foundation

/// "base cinco cinco", "base 55" y "base cincuenta y cinco" quedan todas como "base55".
enum Matcher {
    private static let units: [String: Int] = {
        let u = ["cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve",
                 "diez", "once", "doce", "trece", "catorce", "quince", "dieciseis", "diecisiete",
                 "dieciocho", "diecinueve", "veinte", "veintiuno", "veintidos", "veintitres",
                 "veinticuatro", "veinticinco", "veintiseis", "veintisiete", "veintiocho", "veintinueve"]
        var d: [String: Int] = [:]
        for (i, w) in u.enumerated() { d[w] = i }
        d["un"] = 1; d["una"] = 1; d["veintiun"] = 21
        return d
    }()
    private static let tens: [String: Int] = [
        "treinta": 30, "cuarenta": 40, "cincuenta": 50, "sesenta": 60,
        "setenta": 70, "ochenta": 80, "noventa": 90,
    ]

    static func norm(_ s: String) -> String {
        let folded = s.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "es"))
            .lowercased()
        let cleaned = String(folded.map { ($0.isLetter || $0.isNumber) ? $0 : " " })
        let w = cleaned.split(separator: " ").map(String.init)
        var out = ""
        var i = 0
        while i < w.count {
            let k = w[i]
            if var n = tens[k] {
                if i + 2 < w.count, w[i + 1] == "y", let u = units[w[i + 2]], u < 10 {
                    n += u
                    i += 2
                }
                out += String(n)
            } else if let u = units[k] {
                out += String(u)
            } else {
                out += k
            }
            i += 1
        }
        return out
    }

    static func phrases(_ raw: String) -> [String] {
        raw.split(separator: ",").map { norm(String($0)) }.filter { $0.count >= 3 }
    }

    static func matches(_ heard: String, _ raw: String) -> Bool {
        let h = norm(heard)
        guard !h.isEmpty else { return false }
        return phrases(raw).contains { containsWhole(h, $0) }
    }

    /// Como contains(), pero «base5» no coincide dentro de «base55».
    private static func containsWhole(_ h: String, _ p: String) -> Bool {
        let hc = Array(h), pc = Array(p)
        guard pc.count <= hc.count else { return false }
        for i in 0...(hc.count - pc.count) where Array(hc[i..<(i + pc.count)]) == pc {
            let end = i + pc.count
            let okStart = i == 0 || !pc[0].isNumber || !hc[i - 1].isNumber
            let okEnd = end == hc.count || !pc[pc.count - 1].isNumber || !hc[end].isNumber
            if okStart && okEnd { return true }
        }
        return false
    }
}
