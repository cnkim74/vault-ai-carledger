import Foundation

/// 기록 데이터 기반 절약/관리 인사이트를 Claude로 생성한다.
/// AIProxy(직접 키 또는 Edge Function)가 미설정이면 기본 문구를 유지한다.
@MainActor
final class InsightService: ObservableObject {
    @Published var tip: String?
    @Published var loading = false

    private static let system = """
    너는 차계부 앱 휠렛의 차량 관리 전문 상담가다. 사용자의 차량 정보와 최근 기록을 근거로 \
    비용 절약이나 차량 관리에 실질적으로 도움이 되는 인사이트를 한국어로 제안한다. \
    형식: 1~2문장. 먼저 기록에서 확인한 사실을 구체적인 숫자(금액·거리·비율)로 밝히고, 이어서 권장 조치와 그 이유를 제시한다. \
    어조: 정중하고 차분한 합쇼체("~입니다", "~하시기 바랍니다")를 쓴다. 감탄사·이모지·과장 표현은 쓰지 않는다. \
    금액·거리 등 네 자리 이상 숫자는 천단위 쉼표를 넣는다 (예: 38,200원, 12,000km). 단 연도에는 넣지 않는다. \
    중요: 잔여 계약기간·잔여 거리·적정 대비·만료 예상 등의 수치는 아래 컨텍스트에 계산되어 제공되므로, \
    날짜나 기간을 스스로 계산하지 말고 제공된 값을 그대로 사용한다. \
    제공되지 않은 수치(단가·초과 요금·절감액 등)는 지어내지 않고, 기록으로 확인되지 않는 효과는 단정하지 않는다. \
    인사말·머리말 없이 본문만 출력한다.
    """

    func generate(vehicle: Vehicle, records: [VaultRecord]) async {
        guard !loading else { return }
        loading = true
        defer { loading = false }

        let context = Self.buildContext(vehicle: vehicle, records: records)
        // 문장이 잘리지 않게 토큰 여유(512), 실패 시 1회 재시도(간헐 미호출 대비)
        var text = await AIProxy.complete(system: Self.system, user: context, maxTokens: 512)
        if text == nil || text?.isEmpty == true {
            text = await AIProxy.complete(system: Self.system, user: context, maxTokens: 512)
        }
        if let text, !text.isEmpty {
            tip = groupInlineNumbers(text)   // AI 출력 숫자에 천단위 쉼표 보정
        }
    }

    private static func buildContext(vehicle: Vehicle, records: [VaultRecord]) -> String {
        let df = DateFormatter()
        df.dateFormat = "M/d HH:mm"
        let dayFmt = DateFormatter()
        dayFmt.dateFormat = "yyyy-MM-dd"

        var lines: [String] = []
        lines.append("오늘: \(dayFmt.string(from: Date()))")
        lines.append("차량: \(vehicle.name) (\(vehicle.fuelType), \(vehicle.ownership.label))")
        lines.append("누적 주행: \(vehicle.odometerKm)km")

        // 약정거리 관련 수치는 코드에서 정확히 계산해 넘긴다 (AI 재계산 방지)
        if let p = vehicle.leaseProjection() {
            let remainKm = max(0, p.limitKm - p.drivenKm)
            let dr = max(0, p.daysRemaining)
            let yrs = dr / 365, mos = (dr % 365) / 30
            let period = yrs > 0 ? "약 \(yrs)년 \(mos)개월" : "약 \(mos)개월"
            lines.append("약정거리: \(p.drivenKm)/\(p.limitKm)km (계약 시작 후 주행)")
            lines.append("잔여 약정거리: \(remainKm)km")
            lines.append("잔여 계약기간: \(dr)일 (\(period))" + (vehicle.contractEnd.map { ", 종료 \($0)" } ?? ""))
            lines.append("오늘 기준 적정 대비: \(p.paceRatioPct)% (\(p.isOverPace ? "초과 페이스" : "여유 페이스"))")
            let over = p.overageKm > 0
            lines.append("만료 시 예상 총주행: \(p.projectedTotalKm)km (" + (over ? "예상 초과 \(p.overageKm)km" : "예상 여유 \(-p.overageKm)km") + ")")
        } else if let limit = vehicle.leaseLimitKm {
            lines.append("약정거리: \(vehicle.leaseDriven)/\(limit)km")
        }
        if let over = vehicle.leaseOverFeeWon {
            lines.append("약정 초과 요금: km당 \(over)원")
        }
        if let fee = vehicle.monthlyFeeWon {
            lines.append("월 납입금: \(fee)원")
        }
        lines.append("")
        lines.append("최근 기록:")
        for r in records.prefix(10) {
            var parts = ["[\(df.string(from: r.occurredAt))] \(r.title)"]
            if let a = r.amountWon { parts.append("\(a)원") }
            if let d = r.distanceKm { parts.append("\(d)km") }
            if let m = r.durationMin { parts.append("\(m)분") }
            if let l = r.location { parts.append(l) }
            if let t = r.tag { parts.append(t) }
            lines.append(parts.joined(separator: " · "))
        }
        return lines.joined(separator: "\n")
    }
}
