import AppKit

let size = Int(CommandLine.arguments[1])!
let image = NSImage(size: NSSize(width: size, height: size), flipped: false) { rect in
    let scale = rect.width / 1024
    let transform = AffineTransform(scaleByX: scale, byY: scale)
    let tile = NSBezierPath(roundedRect: NSRect(x: 70, y: 70, width: 884, height: 884), xRadius: 205, yRadius: 205)
    tile.transform(using: transform)
    NSGradient(starting: NSColor(srgbRed: 0.19, green: 0.28, blue: 0.32, alpha: 1),
               ending: NSColor(srgbRed: 0.08, green: 0.12, blue: 0.17, alpha: 1))!.draw(in: tile, angle: -55)
    for points in [[(270, 507), (500, 741), (733, 741), (503, 507)],
                   [(293, 283), (523, 517), (756, 517), (526, 283)]] {
        let mark = NSBezierPath()
        mark.move(to: NSPoint(x: points[0].0, y: points[0].1))
        for point in points.dropFirst() { mark.line(to: NSPoint(x: point.0, y: point.1)) }
        mark.close()
        mark.transform(using: transform)
        NSColor(srgbRed: 0.51, green: 0.86, blue: 0.78, alpha: 1).setFill()
        mark.fill()
    }
    return true
}
let pixels = NSBitmapImageRep(data: image.tiffRepresentation!)!
try pixels.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: CommandLine.arguments[2]))
