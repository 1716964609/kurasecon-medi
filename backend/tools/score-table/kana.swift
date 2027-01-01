// 名前の読みを、macOS の日本語の分かち書きで作る。標準入力の 1 行ごとに、全角カタカナの読みを 1 行で返す
import Foundation

func reading(_ text: String) -> String {
    let folded = text.applyingTransform(.fullwidthToHalfwidth, reverse: false) ?? text
    let tokenizer = CFStringTokenizerCreate(nil, folded as CFString, CFRangeMake(0, folded.utf16.count), kCFStringTokenizerUnitWordBoundary, Locale(identifier: "ja") as CFLocale)
    var out = ""
    var type = CFStringTokenizerAdvanceToNextToken(tokenizer)
    while !type.isEmpty {
        let range = CFStringTokenizerGetCurrentTokenRange(tokenizer)
        let word = (folded as NSString).substring(with: NSRange(location: range.location, length: range.length))
        let isJapanese = word.unicodeScalars.contains { (0x3040...0x30FF).contains($0.value) || (0x4E00...0x9FFF).contains($0.value) || (0xFF66...0xFF9F).contains($0.value) }
        if isJapanese, let latin = CFStringTokenizerCopyCurrentTokenAttribute(tokenizer, kCFStringTokenizerAttributeLatinTranscription) as? String {
            out += latin.applyingTransform(.latinToKatakana, reverse: false) ?? word
        } else {
            out += word
        }
        type = CFStringTokenizerAdvanceToNextToken(tokenizer)
    }
    return out.trimmingCharacters(in: .whitespaces)
}

while let line = readLine() { print(reading(line)) }
