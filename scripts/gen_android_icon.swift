// 안드로이드 런처 아이콘 생성: iOS 앱 아이콘(AppIcon-1024.png, scripts/gen_app_icon.swift 결과)을
// 적응형 아이콘에 맞게 배치한다.
// - 적응형 아이콘 캔버스는 108dp, 런처가 보여 주는 영역은 가운데 72dp(원형 마스크면 지름 72dp).
//   iOS 아이콘을 72dp 크기로 가운데 두면 'Carage' 글씨가 원형 마스크에서도 잘리지 않는다.
// - 72dp 바깥(시차 효과 때만 보이는 여백)은 아이콘 가장자리 한 줄을 늘여 채운다.
// - 레거시 아이콘(ic_launcher.png)과 Play 스토어 고해상도 아이콘(512px)도 만든다.
// 실행: swiftc -O -o /tmp/gen_android_icon scripts/gen_android_icon.swift
//       /tmp/gen_android_icon <AppIcon-1024.png> <android/app/src/main/res> <Play용 512px 출력.png>
import Foundation
import CoreGraphics
import ImageIO
import UniformTypeIdentifiers

let args = CommandLine.arguments
let iconPath = args[1], resDir = args[2], playOut = args[3]

guard let src = CGImageSourceCreateWithURL(URL(fileURLWithPath: iconPath) as CFURL, nil),
      let icon = CGImageSourceCreateImageAtIndex(src, 0, nil) else { fatalError("아이콘을 읽지 못함") }

let space = CGColorSpaceCreateDeviceRGB()

func makeContext(_ px: Int, alpha: Bool = true) -> CGContext {
    let info = alpha ? CGImageAlphaInfo.premultipliedLast.rawValue : CGImageAlphaInfo.noneSkipLast.rawValue
    let c = CGContext(data: nil, width: px, height: px, bitsPerComponent: 8, bytesPerRow: 0,
                      space: space, bitmapInfo: info)!
    c.interpolationQuality = .high
    return c
}

func save(_ ctx: CGContext, _ path: String) {
    let url = URL(fileURLWithPath: path)
    try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
    let dest = CGImageDestinationCreateWithURL(url as CFURL, UTType.png.identifier as CFString, 1, nil)!
    CGImageDestinationAddImage(dest, ctx.makeImage()!, nil)
    guard CGImageDestinationFinalize(dest) else { fatalError("저장 실패: \(path)") }
}

/// 적응형 아이콘 배경: px×px 캔버스(108dp) 가운데 72dp에 아이콘.
/// 바깥 여백은 아이콘 가장자리 한 줄을 늘여 채운다 (거울 반사는 뒤집힌 글씨가 보여서 쓰지 않음).
func adaptiveBackground(_ px: Int) -> CGContext {
    let c = makeContext(px, alpha: false)
    let S = CGFloat(px)
    let inner = S * 72 / 108
    let o = (S - inner) / 2
    let w = icon.width, h = icon.height
    // CGImage 자르기 좌표는 위에서부터, 그리기 좌표는 아래에서부터
    func strip(_ x: Int, _ y: Int, _ cw: Int, _ ch: Int) -> CGImage { icon.cropping(to: CGRect(x: x, y: y, width: cw, height: ch))! }
    let topRow = strip(0, 0, w, 2), bottomRow = strip(0, h - 2, w, 2)
    let leftCol = strip(0, 0, 2, h), rightCol = strip(w - 2, 0, 2, h)
    c.draw(topRow, in: CGRect(x: o, y: o + inner, width: inner, height: o))
    c.draw(bottomRow, in: CGRect(x: o, y: 0, width: inner, height: o))
    c.draw(leftCol, in: CGRect(x: 0, y: o, width: o, height: inner))
    c.draw(rightCol, in: CGRect(x: o + inner, y: o, width: o, height: inner))
    c.draw(strip(0, 0, 2, 2), in: CGRect(x: 0, y: o + inner, width: o, height: o))
    c.draw(strip(w - 2, 0, 2, 2), in: CGRect(x: o + inner, y: o + inner, width: o, height: o))
    c.draw(strip(0, h - 2, 2, 2), in: CGRect(x: 0, y: 0, width: o, height: o))
    c.draw(strip(w - 2, h - 2, 2, 2), in: CGRect(x: o + inner, y: 0, width: o, height: o))
    c.draw(icon, in: CGRect(x: o, y: o, width: inner, height: inner))
    // 바깥 여백은 살짝 어둡게 (시차로 보일 때 눈에 덜 띄게)
    c.saveGState()
    c.addRect(CGRect(x: 0, y: 0, width: S, height: S))
    c.addRect(CGRect(x: o, y: o, width: inner, height: inner))
    c.setFillColor(CGColor(red: 0, green: 0, blue: 0, alpha: 0.35))
    c.fillPath(using: .evenOdd)
    c.restoreGState()
    return c
}

/// 전체 아이콘을 그대로 축소 (레거시·Play 스토어용)
func plain(_ px: Int, round: Bool) -> CGContext {
    let c = makeContext(px, alpha: round)
    let r = CGRect(x: 0, y: 0, width: px, height: px)
    if round {
        c.addEllipse(in: r)
        c.clip()
    }
    c.draw(icon, in: r)
    return c
}

let densities: [(String, Double)] = [("mdpi", 1), ("hdpi", 1.5), ("xhdpi", 2), ("xxhdpi", 3), ("xxxhdpi", 4)]
for (name, scale) in densities {
    let adaptive = Int(108 * scale)
    let legacy = Int(48 * scale)
    save(adaptiveBackground(adaptive), "\(resDir)/mipmap-\(name)/ic_launcher_background.png")
    save(makeContext(adaptive), "\(resDir)/mipmap-\(name)/ic_launcher_foreground.png")   // 투명 전경
    save(plain(legacy, round: false), "\(resDir)/mipmap-\(name)/ic_launcher.png")
    save(plain(legacy, round: true), "\(resDir)/mipmap-\(name)/ic_launcher_round.png")
}
save(plain(512, round: false), playOut)
print("android icons written to \(resDir), play icon \(playOut)")
