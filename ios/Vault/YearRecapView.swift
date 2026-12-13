import SwiftUI
import UIKit
import LinkPresentation

/// 연간 결산 화면 — 선택된 차량의 한 해 기록을 세로형 카드(9:16)로 보여주고 이미지로 공유한다.
/// 수치 계산은 `YearRecap`이 맡고, 여기서는 불러오기·표시·공유만 한다.
struct YearRecapView: View {
    @ObservedObject var store: VaultStore
    @Environment(\.dismiss) private var dismiss

    private let year = YearRecap.featuredYear()
    @State private var recap: YearRecap?
    @State private var share: SharePayload?
    @State private var renderFailed = false

    private struct SharePayload: Identifiable {
        let id = UUID()
        let image: UIImage
    }

    private var vehicle: Vehicle { store.vehicle }

    var body: some View {
        NavigationStack {
            Group {
                if let recap {
                    if recap.isEmpty { emptyState } else { content(recap) }
                } else {
                    VStack(spacing: 12) {
                        ProgressView().tint(Theme.gold)
                        Text("결산을 불러오는 중…").font(pd(12)).foregroundStyle(Theme.muted)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            }
            .background(LinearGradient(colors: [Theme.bgTop, Theme.bgBottom], startPoint: .top, endPoint: .bottom).ignoresSafeArea())
            .foregroundStyle(Theme.text)
            .navigationTitle(String(format: L("%d 내 차 결산"), year))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("닫기") { dismiss() } } }
        }
        .tint(Theme.gold)
        .preferredColorScheme(.dark)
        .task(id: vehicle.id) { await load() }
        .sheet(item: $share) {
            ShareSheet(items: [RecapShareItem(image: $0.image, title: String(format: L("%d 내 차 결산"), year))])
        }
        .alert("이미지를 만들지 못했어요. 다시 시도해 주세요.", isPresented: $renderFailed) {
            Button("닫기", role: .cancel) {}
        }
    }

    private func load() async {
        #if DEBUG
        // 화면 확인용 샘플 기록 (디버그 빌드 전용, 서버 저장 없음): RECAP_SAMPLE=1 전체, few 3건, all 주유 포함.
        // 그 밖의 값(예: vehicle)은 샘플 차량만 두고 기록은 아래의 실제 경로로 읽는다.
        if let mode = ProcessInfo.processInfo.environment["RECAP_SAMPLE"], ["1", "few", "all"].contains(mode) {
            var sample = YearRecapSample.records(year: year)
            if mode == "few" { sample = Array(sample.prefix(3)) }
            if mode == "all" { sample += YearRecapSample.fuelRecords(year: year) }   // 4종류 구성 확인용
            recap = YearRecap.make(year: year, vehicle: vehicle, records: sample)
            return
        }
        #endif
        // 한 해 기록 전체를 따로 읽고, 실패하면 이미 불러온 기록으로 계산한다.
        let records = await store.fetchRecords(year: year) ?? store.records
        recap = YearRecap.make(year: year, vehicle: vehicle, records: records)
    }

    // ── 결산 카드 + 공유 ───────────────────────────────

    private func card(_ recap: YearRecap) -> YearRecapCard {
        YearRecapCard(recap: recap, vehicleName: vehicle.name, usesFuel: vehicle.usesFuel)
    }

    private func content(_ recap: YearRecap) -> some View {
        VStack(spacing: 12) {
            GeometryReader { geo in
                let size = YearRecapCard.size
                let scale = min(geo.size.width / size.width, geo.size.height / size.height)
                card(recap)
                    .clipShape(RoundedRectangle(cornerRadius: 22))
                    .overlay(RoundedRectangle(cornerRadius: 22).stroke(Theme.gold.opacity(0.25), lineWidth: 1))
                    .scaleEffect(scale)
                    .frame(width: size.width * scale, height: size.height * scale)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }

            Group {
                if recap.recordCount < 5 {
                    Text(verbatim: String(format: L("기록 %d건으로 만든 결산이에요. 기록이 쌓이면 더 정확해져요."), recap.recordCount))
                } else {
                    Text("결산은 이 차량에 입력된 기록으로만 계산해요. 금액이 없는 기록은 지출에 포함되지 않아요.")
                }
            }
            .font(pd(10.5)).foregroundStyle(Theme.muted)
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)

            Button { shareCard(recap) } label: {
                Label("이미지로 공유", systemImage: "square.and.arrow.up")
                    .font(pd(14, .semibold)).foregroundStyle(Theme.ink)
                    .frame(maxWidth: .infinity).padding(.vertical, 14)
                    .background(Theme.goldGradient).clipShape(RoundedRectangle(cornerRadius: 14))
            }
        }
        .padding(EdgeInsets(top: 8, leading: 20, bottom: 14, trailing: 20))
    }

    /// 카드를 1080×1920 이미지로 그려 공유 시트에 넘긴다.
    private func shareCard(_ recap: YearRecap) {
        let renderer = ImageRenderer(content: card(recap))
        renderer.scale = 3
        renderer.isOpaque = true
        if let image = renderer.uiImage {
            share = SharePayload(image: image)
        } else {
            renderFailed = true
        }
    }

    // ── 빈 상태 ───────────────────────────────────────

    private var emptyState: some View {
        VStack(spacing: 10) {
            Image(systemName: "tray")
                .font(.system(size: 34)).foregroundStyle(Theme.gold.opacity(0.8))
                .padding(.bottom, 4)
            Text(verbatim: String(format: L("%d년 기록이 아직 없어요"), year))
                .font(pd(16, .semibold))
            if !vehicle.name.isEmpty {
                Text(verbatim: vehicle.name).font(pd(12, .medium)).foregroundStyle(Theme.silver)
            }
            Text("충전·주유·정비 기록을 추가하면 이 차의 결산을 볼 수 있어요.")
                .font(pd(12.5)).foregroundStyle(Theme.muted)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(32)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

/// 공유 시트에 이미지와 함께 제목·미리보기를 넘긴다.
final class RecapShareItem: NSObject, UIActivityItemSource {
    private let image: UIImage
    private let title: String

    init(image: UIImage, title: String) {
        self.image = image
        self.title = title
    }

    func activityViewControllerPlaceholderItem(_ controller: UIActivityViewController) -> Any { image }

    func activityViewController(_ controller: UIActivityViewController,
                                itemForActivityType activityType: UIActivity.ActivityType?) -> Any? { image }

    func activityViewControllerLinkMetadata(_ controller: UIActivityViewController) -> LPLinkMetadata? {
        let meta = LPLinkMetadata()
        meta.title = title
        meta.imageProvider = NSItemProvider(object: image)
        meta.iconProvider = NSItemProvider(object: image)
        return meta
    }
}

/// 공유용 결산 카드 — 고정 크기 360×640pt(9:16). 3배로 그리면 1080×1920.
struct YearRecapCard: View {
    let recap: YearRecap
    let vehicleName: String
    let usesFuel: Bool

    static let size = CGSize(width: 360, height: 640)

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            header
            hero.padding(.top, 22)
            if !recap.spendBreakdown.isEmpty { breakdown.padding(.top, 12) }
            grid.padding(.top, 10)
            if recap.topMonth != nil { monthly.padding(.top, 16) }
            if let mix = recap.chargeMix { chargeMix(mix).padding(.top, 16) }
            Spacer(minLength: 0)
            footer
        }
        .padding(EdgeInsets(top: 38, leading: 28, bottom: 30, trailing: 28))
        .frame(width: Self.size.width, height: Self.size.height)
        .background(background)
        .foregroundStyle(Theme.text)
        .environment(\.colorScheme, .dark)
    }

    private var background: some View {
        ZStack {
            LinearGradient(colors: [Theme.bgTop, Theme.bgBottom], startPoint: .top, endPoint: .bottom)
            RadialGradient(colors: [Theme.gold.opacity(0.22), .clear],
                           center: .topTrailing, startRadius: 0, endRadius: 320)
            RoundedRectangle(cornerRadius: 14)
                .stroke(Theme.gold.opacity(0.22), lineWidth: 1)
                .padding(12)
        }
    }

    // 제목 · 차량명 · 기간
    private var header: some View {
        VStack(alignment: .leading, spacing: 7) {
            Text(verbatim: String(format: L("%d 내 차 결산"), recap.year))
                .font(gm(24, .bold)).foregroundStyle(Theme.goldGradient)
                .lineLimit(1).minimumScaleFactor(0.6)
            if !vehicleName.isEmpty {
                Text(verbatim: vehicleName).font(pd(15, .semibold)).lineLimit(1).minimumScaleFactor(0.7)
            }
            Text(verbatim: String(format: L("%@ – %@ · 기록 %d건"),
                                  Self.dayText(recap.periodStart), Self.dayText(recap.periodEnd), recap.recordCount))
                .font(pd(10.5)).foregroundStyle(Theme.muted)
                .lineLimit(1).minimumScaleFactor(0.7)
        }
    }

    private var hero: some View {
        VStack(alignment: .leading, spacing: 5) {
            Text("총 지출").font(pd(12)).foregroundStyle(Theme.muted)
            Text(verbatim: recap.hasSpend ? won(recap.totalSpend) : "—")
                .font(gm(36, .bold)).lineLimit(1).minimumScaleFactor(0.5)
            if !recap.hasSpend {
                Text("금액 기록 없음").font(pd(10)).foregroundStyle(Theme.muted)
            }
        }
    }

    // 지출 구성 — 총 지출을 이루는 종류를 모두 적는다 (합 = 총 지출)
    private var breakdown: some View {
        VStack(spacing: 7) {
            ForEach(recap.spendBreakdown, id: \.category) { item in
                HStack(alignment: .firstTextBaseline) {
                    Text(verbatim: L(Self.label(item.category))).font(pd(11.5)).foregroundStyle(Theme.muted2)
                    Spacer(minLength: 8)
                    Text(verbatim: won(item.amount)).font(gm(13.5, .bold)).lineLimit(1)
                }
            }
        }
        .padding(EdgeInsets(top: 11, leading: 12, bottom: 11, trailing: 12))
        .background(Color.white.opacity(0.04))
        .clipShape(RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Theme.cardBorder, lineWidth: 1))
    }

    private static func label(_ category: YearRecap.SpendCategory) -> String {
        switch category {
        case .charge: return "충전"
        case .fuel: return "주유"
        case .maintenance: return "정비"
        case .other: return "기타"
        }
    }

    // 주행거리 · km당 비용
    private var grid: some View {
        HStack(spacing: 10) {
            tile(label: "주행거리",
                 value: recap.distance.map { "\(grouped($0.km)) km" } ?? "—",
                 caption: distanceCaption)
            tile(label: "km당 비용",
                 value: recap.costPerKm.map { won($0) } ?? "—",
                 caption: L(recap.costPerKm != nil ? "기록된 금액 기준" : "계산할 기록이 부족해요"))
        }
    }

    /// 주행거리가 연초부터가 아닐 수 있어 근거를 함께 적는다.
    private var distanceCaption: String {
        guard let d = recap.distance else { return L("주행거리 기록 없음") }
        switch d.basis {
        case .odometer(let since, _):
            return String(format: L("%@ 이후"), Self.dayText(since))
        case .driveRecords:
            return L("주행 기록 합계")
        }
    }

    private func tile(label: String, value: String, caption: String? = nil) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(verbatim: L(label)).font(pd(10.5)).foregroundStyle(Theme.muted)
            Text(verbatim: value).font(gm(17, .bold)).lineLimit(1).minimumScaleFactor(0.6)
            if let caption {
                Text(verbatim: caption).font(pd(8.5)).foregroundStyle(Theme.muted2)
                    .lineLimit(1).minimumScaleFactor(0.7)
            }
        }
        .frame(maxWidth: .infinity, minHeight: 50, alignment: .topLeading)
        .padding(EdgeInsets(top: 11, leading: 12, bottom: 11, trailing: 12))
        .background(Color.white.opacity(0.04))
        .clipShape(RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Theme.cardBorder, lineWidth: 1))
    }

    // 월별 지출 막대 + 가장 많이 쓴 달
    private var monthly: some View {
        let peak = max(1, recap.monthlySpend.max() ?? 1)
        let top = recap.topMonth
        return VStack(alignment: .leading, spacing: 8) {
            Text("월별 지출").font(pd(10.5)).foregroundStyle(Theme.muted)
            HStack(alignment: .bottom, spacing: 5) {
                ForEach(0..<12, id: \.self) { i in
                    let amount = recap.monthlySpend[i]
                    let isTop = top?.month == i + 1
                    VStack(spacing: 4) {
                        RoundedRectangle(cornerRadius: 3)
                            .fill(isTop ? AnyShapeStyle(Theme.goldGradient)
                                        : AnyShapeStyle(amount > 0 ? Theme.gold.opacity(0.32) : Color.white.opacity(0.07)))
                            .frame(height: amount > 0 ? max(3, 28 * CGFloat(amount) / CGFloat(peak)) : 2)
                        Text(verbatim: "\(i + 1)").font(pd(7.5))
                            .foregroundStyle(isTop ? Theme.gold : Theme.muted)
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .frame(height: 42, alignment: .bottom)
            if let top {
                Text(verbatim: String(format: L("가장 많이 쓴 달 %@ · %@"), Self.monthText(top.month), won(top.amount)))
                    .font(pd(11.5, .semibold)).foregroundStyle(Theme.textStrong)
                    .lineLimit(1).minimumScaleFactor(0.7)
            }
        }
    }

    // 충전 유형 비중 (횟수 기준)
    private func chargeMix(_ mix: YearRecap.ChargeMix) -> some View {
        let parts: [(key: String, count: Int, color: Color)] = [
            ("슈퍼차저 %d%%", mix.supercharger, Theme.gold),
            ("완속 %d%%", mix.slow, Theme.silver),
            ("그 외 %d%%", mix.other, Color.white.opacity(0.18)),
        ].filter { $0.count > 0 }
        return VStack(alignment: .leading, spacing: 8) {
            Text(verbatim: String(format: L("충전 %d회"), mix.total)).font(pd(10.5)).foregroundStyle(Theme.muted)
            GeometryReader { geo in
                HStack(spacing: 2) {
                    ForEach(parts, id: \.key) { p in
                        Rectangle().fill(p.color)
                            .frame(width: max(3, (geo.size.width - CGFloat(parts.count - 1) * 2) * CGFloat(p.count) / CGFloat(mix.total)))
                    }
                }
                .frame(width: geo.size.width, alignment: .leading)
                .clipShape(Capsule())
            }
            .frame(height: 7)
            HStack(spacing: 12) {
                ForEach(parts, id: \.key) { p in
                    HStack(spacing: 5) {
                        Circle().fill(p.color).frame(width: 6, height: 6)
                        Text(verbatim: String(format: L(p.key), mix.percent(p.count)))
                            .font(pd(10.5)).foregroundStyle(Theme.textStrong)
                    }
                }
            }
        }
    }

    private var footer: some View {
        HStack(alignment: .lastTextBaseline) {
            Text(verbatim: "Wheelet").font(pd(20, .black)).foregroundStyle(Theme.goldGradient)
            Spacer()
            Text(verbatim: String(recap.year)).font(gm(11)).foregroundStyle(Theme.muted)
        }
    }

    // ── 날짜 표기 (앱 표시 언어 기준) ─────────────────────

    private static var appLocale: Locale {
        Locale(identifier: Bundle.main.preferredLocalizations.first ?? "ko")
    }

    static func dayText(_ date: Date) -> String {
        let f = DateFormatter()
        f.locale = appLocale
        f.setLocalizedDateFormatFromTemplate("MMMd")
        return f.string(from: date)
    }

    static func monthText(_ month: Int) -> String {
        let f = DateFormatter()
        f.locale = appLocale
        let names = f.standaloneMonthSymbols ?? []
        return (1...names.count).contains(month) ? names[month - 1] : "\(month)"
    }
}

#if DEBUG
/// 화면 확인용 샘플 기록 — 디버그 빌드에서 RECAP_SAMPLE 환경변수를 줬을 때만 쓰인다. 서버에 저장하지 않는다.
enum YearRecapSample {
    static func vehicle(from v: Vehicle) -> Vehicle {
        var out = v
        if out.name.isEmpty { out.name = "Model Y Long Range" }
        out.odometerKm = 38_420
        return out
    }

    static func fuelRecords(year: Int) -> [VaultRecord] {
        let cal = Calendar.current
        return [2, 6, 9].compactMap { m in
            guard let date = cal.date(from: DateComponents(year: year, month: m, day: 15, hour: 12)), date <= Date() else { return nil }
            return VaultRecord(id: UUID(), kind: .fuel, title: "주유", occurredAt: date, amountWon: 62_000 + m * 1_000,
                               distanceKm: nil, durationMin: nil, location: nil, tag: nil, aiLogged: false, odometerKm: nil)
        }
    }

    static func records(year: Int) -> [VaultRecord] {
        let cal = Calendar.current
        func rec(_ kind: RecordKind, _ m: Int, _ d: Int, _ won: Int?, _ title: String,
                 odo: Int? = nil, tag: String? = nil) -> VaultRecord {
            let date = cal.date(from: DateComponents(year: year, month: m, day: d, hour: 12)) ?? Date()
            return VaultRecord(id: UUID(), kind: kind, title: title, occurredAt: date, amountWon: won,
                               distanceKm: nil, durationMin: nil, location: nil, tag: tag,
                               aiLogged: false, odometerKm: odo)
        }
        var out: [VaultRecord] = [
            rec(.maintenance, 1, 8, 45_000, "타이어 위치교환", odo: 24_100),
            rec(.maintenance, 7, 2, 386_000, "타이어 교체", odo: 31_900),
            rec(.maintenance, 10, 2, 62_000, "에어컨 필터", odo: 36_200),
            rec(.drive, 5, 5, 18_400, "통행료"),
        ]
        let now = Date()
        for m in 1...12 {
            for (i, d) in [3, 11, 19, 27].enumerated() {
                let superCharger = i % 2 == 0
                out.append(rec(.charge, m, d, superCharger ? 21_000 + m * 700 : 9_800 + i * 400,
                               superCharger ? "슈퍼차저 · 48kWh" : (i == 1 ? "완속충전 · 30kWh" : "고속충전 · 35kWh"),
                               tag: superCharger ? "Tesla" : nil))
            }
        }
        return out.filter { $0.occurredAt <= now }
    }
}
#endif
