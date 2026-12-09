import AVFoundation
import ExpoModulesCore

/// expo-camera가 iOS에서 mov로 저장한 녹화본을 mp4로 옮긴다. 패스스루 내보내기라 영상과 소리(H.264, AAC)는 다시
/// 인코딩하지 않고 그릇만 바꾼다. 결과는 원본과 같은 폴더에 확장자만 바꿔 저장하고, 원본은 지우지 않는다.
public final class VideoContainerModule: Module {
  public func definition() -> ModuleDefinition {
    Name("VideoContainer")

    AsyncFunction("remuxToMp4") { (source: URL) async throws -> String in
      let output = source.deletingPathExtension().appendingPathExtension("mp4")
      if FileManager.default.fileExists(atPath: output.path) {
        try FileManager.default.removeItem(at: output)
      }

      let asset = AVURLAsset(url: source)
      guard let session = AVAssetExportSession(asset: asset, presetName: AVAssetExportPresetPassthrough) else {
        throw ExportSessionUnavailableException()
      }
      // moov 정보를 파일 앞에 두어 내려받는 중에도 재생을 시작할 수 있게 한다.
      session.shouldOptimizeForNetworkUse = true

      if #available(iOS 18.0, *) {
        try await session.export(to: output, as: .mp4)
      } else {
        session.outputURL = output
        session.outputFileType = .mp4
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Void, Error>) in
          session.exportAsynchronously {
            if session.status == .completed {
              continuation.resume()
            } else {
              continuation.resume(throwing: session.error ?? ExportFailedException())
            }
          }
        }
      }
      return output.absoluteString
    }
  }
}

internal final class ExportSessionUnavailableException: Exception, @unchecked Sendable {
  override var reason: String {
    "Passthrough export is not available for this file"
  }
}

internal final class ExportFailedException: Exception, @unchecked Sendable {
  override var reason: String {
    "Export to mp4 did not complete"
  }
}
