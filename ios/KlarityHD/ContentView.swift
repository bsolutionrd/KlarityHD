import SwiftUI
import PhotosUI
import Photos
import AVFoundation
import CoreImage
import CoreImage.CIFilterBuiltins
import UniformTypeIdentifiers

// KlarityHD para iPhone: misma app que en Android, mismo diseño aprobado
// (negro + naranja del logo). Prepara fotos y videos en 1080×1920 para que
// WhatsApp los comprima lo menos posible al subirlos a tu estado.

private let orange = Color(red: 0.961, green: 0.510, blue: 0.122)
private let red = Color(red: 1.0, green: 0.302, blue: 0.180)
private let bg = Color(red: 0.039, green: 0.039, blue: 0.047)
private let card = Color(red: 0.078, green: 0.078, blue: 0.094)
private let line = Color(red: 0.149, green: 0.149, blue: 0.180)
private let mut = Color(red: 0.604, green: 0.604, blue: 0.647)

struct ContentView: View {
    @State private var tab = 0
    @State private var screen = "inicio" // inicio | optimizar | listo
    @State private var quality = "Estado HD"
    @State private var pickerItem: PhotosPickerItem?
    @State private var preview: UIImage?
    @State private var sourceURL: URL?
    @State private var isVideo = false
    @State private var resultURL: URL?
    @State private var resultLabel = ""
    @State private var working = false
    @State private var status = ""
    @State private var slider: Double = 0.5
    @State private var showShare = false
    @AppStorage("auto") private var autoQuality = true
    @AppStorage("copy") private var saveCopy = true
    @AppStorage("history") private var historyRaw = ""
    @State private var updateVersion = ""
    @State private var updateURL: URL?
    @State private var showUpdate = false

    var body: some View {
        ZStack {
            bg.ignoresSafeArea()
            VStack(spacing: 0) {
                header
                ScrollView {
                    VStack(alignment: .leading, spacing: 16) {
                        if tab == 1 {
                            historial
                        } else if tab == 2 {
                            ajustes
                        } else if screen == "optimizar" {
                            optimizar
                        } else if screen == "listo" {
                            listo
                        } else {
                            inicio
                        }
                    }
                    .padding(18)
                }
                navBar
            }
        }
        .preferredColorScheme(.dark)
        .onChange(of: pickerItem) { item in
            guard let item else { return }
            Task { await loadPicked(item) }
        }
        .task { await checkUpdate() }
        .alert("Actualización disponible", isPresented: $showUpdate) {
            Button("Descargar IPA") {
                if let updateURL { UIApplication.shared.open(updateURL) }
            }
            Button("Después", role: .cancel) { }
        } message: {
            Text("KlarityHD \(updateVersion) ya está disponible. En iPhone el IPA se instala con AltStore o Sideloadly.")
        }
        .sheet(isPresented: $showShare) {
            if let url = resultURL {
                ShareSheet(items: [url])
            }
        }
    }

    // ---------- Actualización dentro de la app ----------
    private func checkUpdate() async {
        guard let url = URL(string: "https://api.github.com/repos/bsolutionrd/KlarityHD/releases?per_page=10"),
              let (data, _) = try? await URLSession.shared.data(from: url),
              let releases = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]
        else { return }
        let current = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0"
        func parts(_ v: String) -> [Int] { v.split(separator: ".").map { Int($0) ?? 0 } }
        for release in releases {
            guard let tag = release["tag_name"] as? String, tag.hasPrefix("ios-v") else { continue }
            let version = String(tag.dropFirst(5))
            let a = parts(version), b = parts(current)
            let newer = zip(a, b + [0, 0, 0]).first { $0 != $1 }.map { $0 > $1 } ?? false
            guard newer,
                  let assets = release["assets"] as? [[String: Any]],
                  let ipa = assets.first(where: { ($0["name"] as? String)?.hasSuffix(".ipa") == true }),
                  let link = ipa["browser_download_url"] as? String
            else { return }
            updateVersion = version
            updateURL = URL(string: link)
            showUpdate = true
            return
        }
    }

    private var header: some View {
        HStack(spacing: 12) {
            if let icon = UIImage(named: "AppIcon") ?? Bundle.main.icon {
                Image(uiImage: icon)
                    .resizable().frame(width: 52, height: 52)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
            }
            VStack(alignment: .leading, spacing: 2) {
                Text("KlarityHD").font(.system(size: 24, weight: .heavy)).foregroundColor(.white)
                Text("Estados nítidos, sin borrosidad").font(.system(size: 13)).foregroundColor(mut)
            }
            Spacer()
        }
        .padding(.horizontal, 18).padding(.top, 12).padding(.bottom, 6)
    }

    private var navBar: some View {
        HStack {
            navButton(0, "house.fill", "Inicio")
            navButton(1, "clock.arrow.circlepath", "Historial")
            navButton(2, "gearshape.fill", "Ajustes")
        }
        .padding(.vertical, 8)
        .background(Color(red: 0.063, green: 0.063, blue: 0.078))
    }

    private func navButton(_ index: Int, _ icon: String, _ label: String) -> some View {
        Button {
            tab = index
            if index == 0 { screen = "inicio" }
        } label: {
            VStack(spacing: 4) {
                Image(systemName: icon).font(.system(size: 22, weight: .semibold))
                Text(label).font(.system(size: 12, weight: .bold))
            }
            .foregroundColor(tab == index ? orange : mut)
            .frame(maxWidth: .infinity)
        }
    }

    private func primaryButton(_ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label).font(.system(size: 17, weight: .heavy)).foregroundColor(.white)
                .frame(maxWidth: .infinity).frame(height: 58)
                .background(LinearGradient(colors: [red, orange],
                                           startPoint: .leading, endPoint: .trailing))
                .clipShape(RoundedRectangle(cornerRadius: 14))
        }
    }

    private func secondaryButton(_ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label).font(.system(size: 16, weight: .semibold)).foregroundColor(.white)
                .frame(maxWidth: .infinity).frame(height: 56)
                .background(card)
                .overlay(RoundedRectangle(cornerRadius: 14).stroke(line))
                .clipShape(RoundedRectangle(cornerRadius: 14))
        }
    }

    private var inicio: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text("Sube tu estado\nen HD de verdad")
                .font(.system(size: 30, weight: .heavy)).foregroundColor(.white)
            Text("Elige una foto o video y KlarityHD lo prepara para que WhatsApp lo comprima lo menos posible.")
                .font(.system(size: 15)).foregroundColor(mut)
            HStack(spacing: 12) {
                pickCard("▣", "Foto", "JPG · PNG")
                pickCard("▶", "Video", "MP4 · hasta 60 s")
            }
            Text("Calidad del estado").font(.system(size: 17, weight: .bold)).foregroundColor(.white)
            HStack(spacing: 8) {
                ForEach(["Estado HD", "Full HD+", "Original"], id: \.self) { q in
                    Button(q) { quality = q }
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(quality == q ? .white : mut)
                        .padding(.horizontal, 16).frame(height: 44)
                        .background(quality == q
                            ? AnyShapeStyle(LinearGradient(colors: [red, orange],
                                                           startPoint: .leading, endPoint: .trailing))
                            : AnyShapeStyle(card))
                        .clipShape(Capsule())
                }
            }
            PhotosPicker(selection: $pickerItem, matching: .any(of: [.images, .videos])) {
                Text("Elegir foto o video")
                    .font(.system(size: 17, weight: .heavy)).foregroundColor(.white)
                    .frame(maxWidth: .infinity).frame(height: 58)
                    .background(LinearGradient(colors: [red, orange],
                                               startPoint: .leading, endPoint: .trailing))
                    .clipShape(RoundedRectangle(cornerRadius: 14))
            }
            VStack(alignment: .leading, spacing: 6) {
                Text("Cómo funciona").font(.system(size: 16, weight: .bold)).foregroundColor(.white)
                Text("1. Eliges el archivo   2. Se optimiza   3. Lo compartes a tu estado")
                    .font(.system(size: 14)).foregroundColor(mut)
            }
            .padding(16).frame(maxWidth: .infinity, alignment: .leading)
            .background(card).clipShape(RoundedRectangle(cornerRadius: 16))
        }
    }

    private func pickCard(_ icon: String, _ name: String, _ sub: String) -> some View {
        PhotosPicker(selection: $pickerItem,
                     matching: name == "Video" ? .videos : .images) {
            VStack(spacing: 6) {
                Text(icon).font(.system(size: 34)).foregroundColor(.white)
                Text(name).font(.system(size: 17, weight: .bold)).foregroundColor(.white)
                Text(sub).font(.system(size: 13)).foregroundColor(mut)
            }
            .frame(maxWidth: .infinity).padding(.vertical, 22)
            .background(card).clipShape(RoundedRectangle(cornerRadius: 16))
        }
    }

    private var optimizar: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text("Antes / Después").font(.system(size: 24, weight: .heavy)).foregroundColor(.white)
            GeometryReader { geo in
                ZStack(alignment: .topLeading) {
                    if let img = preview {
                        Image(uiImage: img).resizable().scaledToFill()
                            .frame(width: geo.size.width, height: 400).clipped().opacity(0.55)
                        Image(uiImage: img).resizable().scaledToFill()
                            .frame(width: geo.size.width * slider, height: 400).clipped()
                    }
                    badge("DESPUÉS · HD").padding(12)
                    HStack { Spacer(); badge("ANTES").padding(12) }
                }
            }
            .frame(height: 400)
            .background(card).clipShape(RoundedRectangle(cornerRadius: 16))
            Slider(value: $slider, in: 0...1).tint(orange)
            HStack(spacing: 12) {
                infoCard("ORIGINAL", isVideo ? "Video" : "Foto", false)
                infoCard("OPTIMIZADO · \(quality)", targetLabel, true)
            }
            if working {
                ProgressView().tint(orange).frame(maxWidth: .infinity)
            }
            if !status.isEmpty {
                Text(status).font(.system(size: 14)).foregroundColor(mut)
                    .frame(maxWidth: .infinity, alignment: .center)
            }
            primaryButton("Optimizar ahora") { Task { await optimize() } }
            secondaryButton("Elegir otro archivo") { screen = "inicio" }
        }
    }

    private func badge(_ text: String) -> some View {
        Text(text).font(.system(size: 12, weight: .heavy)).foregroundColor(.white)
            .padding(.horizontal, 12).padding(.vertical, 6)
            .background(Color.black.opacity(0.65)).clipShape(Capsule())
    }

    private func infoCard(_ title: String, _ value: String, _ hot: Bool) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(title).font(.system(size: 12)).foregroundColor(hot ? orange : mut)
            Text(value).font(.system(size: 15, weight: .bold)).foregroundColor(.white)
        }
        .padding(14).frame(maxWidth: .infinity, alignment: .leading)
        .background(card)
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(hot ? orange : line))
        .clipShape(RoundedRectangle(cornerRadius: 16))
    }

    private var listo: some View {
        VStack(spacing: 16) {
            Text("✓").font(.system(size: 46, weight: .heavy)).foregroundColor(.white)
                .frame(width: 92, height: 92)
                .background(LinearGradient(colors: [red, orange],
                                           startPoint: .topLeading, endPoint: .bottomTrailing))
                .clipShape(Circle()).padding(.top, 24)
            Text("¡Listo en HD!").font(.system(size: 28, weight: .heavy)).foregroundColor(.white)
            Text(resultLabel).font(.system(size: 15)).foregroundColor(mut)
                .multilineTextAlignment(.center)
            primaryButton("Enviar a mi chat y reenviar") { showShare = true }
            secondaryButton("Subir directo (editor baja calidad)") { showShare = true }
            VStack(alignment: .leading, spacing: 8) {
                Text("El truco de la calidad es REENVIAR:").font(.system(size: 16, weight: .bold)).foregroundColor(.white)
                Text("1. Eliges WhatsApp y tu propio chat\n2. En tu chat, mantén presionado el archivo y toca REENVIAR\n3. Eliges Mi estado: al reenviar, WhatsApp no lo vuelve a comprimir")
                    .font(.system(size: 15)).foregroundColor(mut)
            }
            .padding(16).frame(maxWidth: .infinity, alignment: .leading)
            .background(card).clipShape(RoundedRectangle(cornerRadius: 16))
            secondaryButton("Optimizar otro") { screen = "inicio" }
        }
    }

    private var historial: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Historial").font(.system(size: 24, weight: .heavy)).foregroundColor(.white)
            let items = historyRaw.split(separator: "\n").map(String.init).filter { !$0.isEmpty }
            if items.isEmpty {
                VStack(spacing: 10) {
                    Text("▦").font(.system(size: 44)).foregroundColor(mut)
                    Text("Todavía no optimizas nada")
                        .font(.system(size: 18, weight: .bold)).foregroundColor(.white)
                    Text("Tus fotos y videos en HD aparecerán aquí.")
                        .font(.system(size: 15)).foregroundColor(mut)
                }
                .frame(maxWidth: .infinity).padding(.vertical, 48)
                .background(card).clipShape(RoundedRectangle(cornerRadius: 16))
                primaryButton("Optimizar el primero") { tab = 0; screen = "inicio" }
            } else {
                ForEach(items, id: \.self) { entry in
                    let parts = entry.split(separator: "|").map(String.init)
                    VStack(alignment: .leading, spacing: 4) {
                        Text(parts.first ?? "").font(.system(size: 16, weight: .bold)).foregroundColor(.white)
                        Text(parts.dropFirst().joined(separator: " · "))
                            .font(.system(size: 13)).foregroundColor(mut)
                    }
                    .padding(16).frame(maxWidth: .infinity, alignment: .leading)
                    .background(card).clipShape(RoundedRectangle(cornerRadius: 16))
                }
                secondaryButton("Borrar historial") { historyRaw = "" }
            }
        }
    }

    private var ajustes: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Ajustes").font(.system(size: 24, weight: .heavy)).foregroundColor(.white)
            toggleRow("Calidad automática", "Elige la mejor calidad según el archivo", $autoQuality)
            toggleRow("Guardar copia optimizada", "En tu galería de Fotos", $saveCopy)
            Text("KlarityHD 1.0.6 · Hecha por Perez Systems")
                .font(.system(size: 13)).foregroundColor(mut)
                .frame(maxWidth: .infinity, alignment: .center).padding(.top, 24)
        }
    }

    private func toggleRow(_ name: String, _ desc: String, _ value: Binding<Bool>) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(name).font(.system(size: 16, weight: .bold)).foregroundColor(.white)
                Text(desc).font(.system(size: 13)).foregroundColor(mut)
            }
            Spacer()
            Toggle("", isOn: value).labelsHidden().tint(orange)
        }
        .padding(16).background(card).clipShape(RoundedRectangle(cornerRadius: 16))
    }

    // ---------- Lógica ----------
    private var targetSize: CGSize {
        switch quality {
        case "Full HD+": return CGSize(width: 1440, height: 2560)
        case "Original": return preview?.size ?? CGSize(width: 1080, height: 1920)
        default: return isVideo ? CGSize(width: 720, height: 1280) : CGSize(width: 1080, height: 1920)
        }
    }
    private var targetLabel: String {
        "\(Int(targetSize.width))×\(Int(targetSize.height))"
    }

    private func loadPicked(_ item: PhotosPickerItem) async {
        if let movie = try? await item.loadTransferable(type: MovieFile.self) {
            isVideo = true
            sourceURL = movie.url
            preview = await videoThumbnail(movie.url)
        } else if let data = try? await item.loadTransferable(type: Data.self),
                  let img = UIImage(data: data) {
            isVideo = false
            preview = img
            let url = FileManager.default.temporaryDirectory
                .appendingPathComponent("klarityhd-src-\(Int(Date().timeIntervalSince1970)).jpg")
            try? data.write(to: url)
            sourceURL = url
        } else {
            status = "No se pudo leer el archivo"
            return
        }
        if autoQuality { quality = "Estado HD" }
        screen = "optimizar"
    }

    private func videoThumbnail(_ url: URL) async -> UIImage? {
        let asset = AVURLAsset(url: url)
        let gen = AVAssetImageGenerator(asset: asset)
        gen.appliesPreferredTrackTransform = true
        guard let cg = try? await gen.image(at: .zero).image else { return nil }
        return UIImage(cgImage: cg)
    }

    private func optimize() async {
        working = true
        status = "Optimizando…"
        do {
            let url: URL
            if isVideo {
                guard let src = sourceURL else { throw err("Sin video") }
                url = try await optimizeVideo(src)
            } else {
                guard let img = preview else { throw err("Sin foto") }
                url = try optimizeImage(img)
            }
            if saveCopy { saveToPhotos(url) }
            resultURL = url
            let size = (try? FileManager.default.attributesOfItem(atPath: url.path)[.size] as? Int) ?? nil
            resultLabel = "\(targetLabel) · \(quality)" +
                (size.map { " · " + fmtSize($0) } ?? "") +
                (saveCopy ? "\nGuardado en tu galería." : "")
            let fmt = DateFormatter()
            fmt.locale = Locale(identifier: "es")
            fmt.dateFormat = "d MMM yyyy, h:mm a"
            let entry = "\(isVideo ? "Video" : "Foto")|\(quality)|\(targetLabel)|\(fmt.string(from: Date()))"
            historyRaw = (entry + "\n" + historyRaw).trimmingCharacters(in: .whitespacesAndNewlines)
            status = ""
            screen = "listo"
        } catch {
            status = "No se pudo optimizar: \(error.localizedDescription)"
        }
        working = false
    }

    private func err(_ message: String) -> NSError {
        NSError(domain: "KlarityHD", code: 1, userInfo: [NSLocalizedDescriptionKey: message])
    }

    private func fmtSize(_ bytes: Int) -> String {
        bytes < 1_000_000 ? "\(bytes / 1000) KB"
            : String(format: "%.1f MB", Double(bytes) / 1_000_000)
    }

    private func optimizeImage(_ image: UIImage) throws -> URL {
        let target = targetSize
        let renderer = UIGraphicsImageRenderer(size: target)
        let composed = renderer.image { ctx in
            // Fondo desenfocado que rellena si la foto no es 9:16
            let bgScale = max(target.width / image.size.width, target.height / image.size.height)
            let bgSize = CGSize(width: image.size.width * bgScale,
                                height: image.size.height * bgScale)
            let bgRect = CGRect(x: (target.width - bgSize.width) / 2,
                                y: (target.height - bgSize.height) / 2,
                                width: bgSize.width, height: bgSize.height)
            if let blurred = blur(image) {
                blurred.draw(in: bgRect)
            } else {
                image.draw(in: bgRect)
            }
            UIColor.black.withAlphaComponent(0.28).setFill()
            ctx.fill(CGRect(origin: .zero, size: target))
            // Foto completa, sin recortar
            let fit = min(target.width / image.size.width, target.height / image.size.height)
            let fgSize = CGSize(width: image.size.width * fit, height: image.size.height * fit)
            image.draw(in: CGRect(x: (target.width - fgSize.width) / 2,
                                  y: (target.height - fgSize.height) / 2,
                                  width: fgSize.width, height: fgSize.height))
        }
        let sharp = sharpen(composed) ?? composed
        guard let data = sharp.jpegData(compressionQuality: 0.92) else {
            throw err("No se pudo crear la imagen")
        }
        let url = FileManager.default.temporaryDirectory
            .appendingPathComponent("KlarityHD_\(Int(Date().timeIntervalSince1970)).jpg")
        try data.write(to: url)
        return url
    }

    private func blur(_ image: UIImage) -> UIImage? {
        guard let ci = CIImage(image: image) else { return nil }
        let filter = CIFilter.gaussianBlur()
        filter.inputImage = ci.clampedToExtent()
        filter.radius = 40
        guard let out = filter.outputImage?.cropped(to: ci.extent) else { return nil }
        let ctx = CIContext()
        guard let cg = ctx.createCGImage(out, from: ci.extent) else { return nil }
        return UIImage(cgImage: cg, scale: image.scale, orientation: image.imageOrientation)
    }

    private func sharpen(_ image: UIImage) -> UIImage? {
        guard let ci = CIImage(image: image) else { return nil }
        let filter = CIFilter.sharpenLuminance()
        filter.inputImage = ci
        filter.sharpness = 0.6
        guard let out = filter.outputImage else { return nil }
        let ctx = CIContext()
        guard let cg = ctx.createCGImage(out, from: ci.extent) else { return nil }
        return UIImage(cgImage: cg, scale: image.scale, orientation: image.imageOrientation)
    }

    private func optimizeVideo(_ src: URL) async throws -> URL {
        let asset = AVURLAsset(url: src)
        let target = targetSize
        guard let track = try await asset.loadTracks(withMediaType: .video).first else {
            throw err("El video no tiene pista de imagen")
        }
        let natural = try await track.load(.naturalSize)
        let transform = try await track.load(.preferredTransform)
        let rotated = natural.applying(transform)
        let srcSize = CGSize(width: abs(rotated.width), height: abs(rotated.height))
        let scale = max(target.width / srcSize.width, target.height / srcSize.height)
        let scaled = CGSize(width: srcSize.width * scale, height: srcSize.height * scale)

        let composition = AVMutableVideoComposition()
        composition.renderSize = target
        composition.frameDuration = CMTime(value: 1, timescale: 30)
        let instruction = AVMutableVideoCompositionInstruction()
        instruction.timeRange = CMTimeRange(start: .zero, duration: try await asset.load(.duration))
        let layer = AVMutableVideoCompositionLayerInstruction(assetTrack: track)
        var t = transform
        t = t.concatenating(CGAffineTransform(scaleX: scale, y: scale))
        t = t.concatenating(CGAffineTransform(
            translationX: (target.width - scaled.width) / 2,
            y: (target.height - scaled.height) / 2))
        layer.setTransform(t, at: .zero)
        instruction.layerInstructions = [layer]
        composition.instructions = [instruction]

        // Estado HD usa preset 720p: HighestQuality generaba ~9 Mbps
        // (17 MB en 15 s) y WhatsApp lo aplastaba a ~2 MB en su editor.
        let preset = quality == "Estado HD" ? AVAssetExportPreset1280x720
            : quality == "Full HD+" ? AVAssetExportPreset1920x1080
            : AVAssetExportPresetHighestQuality
        guard let session = AVAssetExportSession(
            asset: asset, presetName: preset) else {
            throw err("No se pudo preparar el video")
        }
        let out = FileManager.default.temporaryDirectory
            .appendingPathComponent("KlarityHD_\(Int(Date().timeIntervalSince1970)).mp4")
        session.outputURL = out
        session.outputFileType = .mp4
        session.videoComposition = composition
        session.shouldOptimizeForNetworkUse = true
        await session.export()
        if session.status != .completed {
            throw session.error ?? err("La exportación falló")
        }
        return out
    }

    private func saveToPhotos(_ url: URL) {
        PHPhotoLibrary.requestAuthorization(for: .addOnly) { auth in
            guard auth == .authorized || auth == .limited else { return }
            PHPhotoLibrary.shared().performChanges {
                if self.isVideo {
                    PHAssetChangeRequest.creationRequestForAssetFromVideo(atFileURL: url)
                } else {
                    PHAssetChangeRequest.creationRequestForAssetFromImage(atFileURL: url)
                }
            }
        }
    }
}

private struct MovieFile: Transferable {
    let url: URL
    static var transferRepresentation: some TransferRepresentation {
        FileRepresentation(contentType: .movie) { movie in
            SentTransferredFile(movie.url)
        } importing: { received in
            let copy = FileManager.default.temporaryDirectory
                .appendingPathComponent("klarityhd-src-\(Int(Date().timeIntervalSince1970)).mov")
            try? FileManager.default.removeItem(at: copy)
            try FileManager.default.copyItem(at: received.file, to: copy)
            return MovieFile(url: copy)
        }
    }
}

private struct ShareSheet: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }
    func updateUIViewController(_ vc: UIActivityViewController, context: Context) {}
}

private extension Bundle {
    var icon: UIImage? {
        guard let icons = infoDictionary?["CFBundleIcons"] as? [String: Any],
              let primary = icons["CFBundlePrimaryIcon"] as? [String: Any],
              let files = primary["CFBundleIconFiles"] as? [String],
              let last = files.last else { return nil }
        return UIImage(named: last)
    }
}
