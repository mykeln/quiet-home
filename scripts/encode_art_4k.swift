// Encodes each catalog artwork as a one-frame 3840×2160 HEVC Main10 still for the TV's video plane.
// Usage: encode_art_4k <catalog.json> <images-dir> <out-dir> [--quality 0.0-1.0] [--only id,id] [--pattern]
import AVFoundation
import CoreGraphics
import Foundation
import ImageIO
import VideoToolbox

let width = 3840, height = 2160
var args = Array(CommandLine.arguments.dropFirst())
func option(_ name: String) -> String? {
    guard let i = args.firstIndex(of: name), i + 1 < args.count else { return nil }
    let value = args[i + 1]; args.removeSubrange(i...(i + 1)); return value
}
let quality = Double(option("--quality") ?? "0.7")!
let only = option("--only").map { Set($0.split(separator: ",").map(String.init)) }
let pattern = args.contains("--pattern"); args.removeAll { $0 == "--pattern" }
guard args.count == 3 else { FileHandle.standardError.write("usage: encode_art_4k <catalog.json> <images-dir> <out-dir> [--quality q] [--only ids] [--pattern]\n".data(using: .utf8)!); exit(2) }
let catalogURL = URL(fileURLWithPath: args[0]), imagesDir = URL(fileURLWithPath: args[1]), outDir = URL(fileURLWithPath: args[2])
try FileManager.default.createDirectory(at: outDir, withIntermediateDirectories: true)

func pixelBuffer(draw: (CGContext) -> Void) -> CVPixelBuffer {
    var buffer: CVPixelBuffer?
    CVPixelBufferCreate(nil, width, height, kCVPixelFormatType_32BGRA,
                        [kCVPixelBufferCGImageCompatibilityKey: true, kCVPixelBufferCGBitmapContextCompatibilityKey: true] as CFDictionary, &buffer)
    let pb = buffer!
    CVPixelBufferLockBaseAddress(pb, [])
    let context = CGContext(data: CVPixelBufferGetBaseAddress(pb), width: width, height: height, bitsPerComponent: 8,
                            bytesPerRow: CVPixelBufferGetBytesPerRow(pb), space: CGColorSpace(name: CGColorSpace.itur_709)!,
                            bitmapInfo: CGImageAlphaInfo.premultipliedFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue)!
    draw(context)
    CVPixelBufferUnlockBaseAddress(pb, [])
    return pb
}

func encode(_ pb: CVPixelBuffer, to url: URL) throws {
    let partial = url.appendingPathExtension("part")
    try? FileManager.default.removeItem(at: partial)
    let writer = try AVAssetWriter(outputURL: partial, fileType: .mp4)
    let input = AVAssetWriterInput(mediaType: .video, outputSettings: [
        AVVideoCodecKey: AVVideoCodecType.hevc, AVVideoWidthKey: width, AVVideoHeightKey: height,
        AVVideoColorPropertiesKey: [AVVideoColorPrimariesKey: AVVideoColorPrimaries_ITU_R_709_2,
                                    AVVideoTransferFunctionKey: AVVideoTransferFunction_ITU_R_709_2,
                                    AVVideoYCbCrMatrixKey: AVVideoYCbCrMatrix_ITU_R_709_2],
        AVVideoCompressionPropertiesKey: [AVVideoQualityKey: quality,
                                          AVVideoProfileLevelKey: kVTProfileLevel_HEVC_Main10_AutoLevel as String,
                                          AVVideoMaxKeyFrameIntervalKey: 1]])
    input.expectsMediaDataInRealTime = false
    let adaptor = AVAssetWriterInputPixelBufferAdaptor(assetWriterInput: input, sourcePixelBufferAttributes: nil)
    writer.add(input)
    guard writer.startWriting() else { throw writer.error! }
    writer.startSession(atSourceTime: .zero)
    while !input.isReadyForMoreMediaData { usleep(1000) }
    guard adaptor.append(pb, withPresentationTime: .zero) else { throw writer.error! }
    input.markAsFinished()
    writer.endSession(atSourceTime: CMTime(value: 1, timescale: 1))
    let done = DispatchSemaphore(value: 0)
    writer.finishWriting { done.signal() }
    done.wait()
    guard writer.status == .completed else { throw writer.error ?? NSError(domain: "encode", code: 1) }
    try? FileManager.default.removeItem(at: url)
    try FileManager.default.moveItem(at: partial, to: url)
}

/// Same framing as the launcher's former bitmap path: catalog crop bounds, then the largest centred 16:9 area.
func artwork(_ image: CGImage, bounds: [Double]?) -> CGImage? {
    let w = Double(image.width), h = Double(image.height)
    var area = CGRect(x: 0, y: 0, width: w, height: h)
    if let b = bounds, b.count == 4 {
        area = CGRect(x: (w * b[0]).rounded(), y: (h * b[1]).rounded(), width: (w * b[2]).rounded() - (w * b[0]).rounded(), height: (h * b[3]).rounded() - (h * b[1]).rounded())
    }
    let cw = min(area.width, (area.height * 16 / 9).rounded()), ch = min(area.height, (area.width * 9 / 16).rounded())
    guard cw >= 1920, ch >= 1080 else { return nil }
    return image.cropping(to: CGRect(x: (area.minX + (area.width - cw) / 2).rounded(.down), y: (area.minY + (area.height - ch) / 2).rounded(.down), width: cw, height: ch))
}

if pattern {
    let pb = pixelBuffer { c in
        c.setFillColor(gray: 0, alpha: 1); c.fill(CGRect(x: 0, y: 0, width: width, height: height))
        c.setFillColor(gray: 1, alpha: 1)
        for x in stride(from: 0, to: width / 2, by: 2) { c.fill(CGRect(x: x, y: height / 2, width: 1, height: height / 2)) }
        for y in stride(from: 0, to: height / 2, by: 2) { c.fill(CGRect(x: 0, y: y, width: width / 2, height: 1)) }
        for x in stride(from: width / 2, to: width, by: 4) { c.fill(CGRect(x: x, y: height / 2, width: 2, height: height / 2)) }
        for y in stride(from: 0, to: height / 2, by: 4) { c.fill(CGRect(x: width / 2, y: y, width: width / 2, height: 2)) }
    }
    try encode(pb, to: outDir.appendingPathComponent("resolution-test.mp4"))
    print("resolution-test.mp4")
    exit(0)
}

let catalog = try JSONSerialization.jsonObject(with: Data(contentsOf: catalogURL)) as! [[String: Any]]
var encoded = 0, skipped = 0, failed: [String] = []
for entry in catalog {
    let id = entry["id"] as! String
    if let only, !only.contains(id) { continue }
    let target = outDir.appendingPathComponent(id + ".mp4")
    if FileManager.default.fileExists(atPath: target.path) { skipped += 1; continue }
    autoreleasepool {
        guard let source = CGImageSourceCreateWithURL(imagesDir.appendingPathComponent(id + ".jpg") as CFURL, nil),
              let image = CGImageSourceCreateImageAtIndex(source, 0, [kCGImageSourceShouldCacheImmediately: true] as CFDictionary),
              let framed = artwork(image, bounds: entry["crop"] as? [Double]) else { failed.append(id); return }
        let pb = pixelBuffer { c in
            c.interpolationQuality = .high
            c.draw(framed, in: CGRect(x: 0, y: 0, width: width, height: height))
        }
        do { try encode(pb, to: target); encoded += 1; print("\(encoded) \(id)") } catch { failed.append(id) }
    }
}
print("encoded=\(encoded) skipped=\(skipped) failed=\(failed.count) \(failed.joined(separator: ","))")
exit(failed.isEmpty ? 0 : 1)
