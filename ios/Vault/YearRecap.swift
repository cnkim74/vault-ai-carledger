import Foundation

/// 연간 결산 — 한 해의 기록에서 계산한 요약 수치.
/// 화면과 분리된 순수 계산이라 `scripts/test_year_recap.sh`로 검증한다.
/// 기록으로 뒷받침되지 않는 값(절약액 등)은 만들지 않고, 근거가 부족하면 nil로 둔다.
struct YearRecap {
    /// 주행거리 산출 근거
    enum DistanceBasis: Equatable {
        /// 누적 주행거리 차이. `since`의 값부터 `until`의 값까지.
        case odometer(since: Date, until: Date)
        /// 주행 기록의 거리 합계
        case driveRecords
    }

    struct Distance: Equatable {
        let km: Int
        let basis: DistanceBasis
    }

    /// 충전 유형별 횟수
    struct ChargeMix: Equatable {
        let supercharger: Int
        let slow: Int
        let other: Int
        var total: Int { supercharger + slow + other }

        func percent(_ count: Int) -> Int {
            guard total > 0 else { return 0 }
            return Int((Double(count) / Double(total) * 100).rounded())
        }
    }

    let year: Int
    /// 집계 구간 [periodStart, periodEnd]. 올해면 끝이 계산 시점, 지난 해면 12월 31일.
    let periodStart: Date
    let periodEnd: Date

    let recordCount: Int
    /// 금액이 입력된 기록 수 (0이면 지출 수치를 보여주지 않는다)
    let spendRecordCount: Int
    let totalSpend: Int
    let chargeSpend: Int
    let fuelSpend: Int
    let maintenanceSpend: Int
    let otherSpend: Int
    /// 1~12월 지출 (index 0 = 1월)
    let monthlySpend: [Int]
    let distance: Distance?
    /// 주행거리 산출 구간의 지출 ÷ 그 구간 주행거리. 근거가 부족하면 nil.
    let costPerKm: Int?
    /// 충전 기록이 있고 슈퍼차저·완속으로 분류된 기록이 하나라도 있을 때만.
    let chargeMix: ChargeMix?

    var isEmpty: Bool { recordCount == 0 }
    var hasSpend: Bool { spendRecordCount > 0 }

    /// 지출 종류. 기타는 충전·주유·정비가 아닌 기록(주행 기록에 적은 통행료·주차비 등)의 금액.
    enum SpendCategory: String, CaseIterable {
        case charge, fuel, maintenance, other
    }

    /// 카드에 보여 주는 지출 구성 — 금액이 있는 종류를 빠짐없이 담아서 합이 항상 `totalSpend`와 같다.
    var spendBreakdown: [(category: SpendCategory, amount: Int)] {
        let all: [(category: SpendCategory, amount: Int)] = [
            (.charge, chargeSpend), (.fuel, fuelSpend), (.maintenance, maintenanceSpend), (.other, otherSpend),
        ]
        return all.filter { $0.amount > 0 }
    }

    /// 지출이 가장 컸던 달. 지출이 없으면 nil, 같은 금액이면 앞선 달.
    var topMonth: (month: Int, amount: Int)? {
        guard let best = monthlySpend.max(), best > 0,
              let idx = monthlySpend.firstIndex(of: best) else { return nil }
        return (idx + 1, best)
    }

    /// km당 비용을 내기 위한 최소 주행거리. 이보다 짧으면 수치가 튀어서 보여주지 않는다.
    static let minKmForCostPerKm = 100

    /// 결산 대상 연도 — 1월에는 지난 해 전체를, 그 외에는 올해(1/1~현재)를 본다.
    static func featuredYear(asOf: Date = Date(), calendar: Calendar = .current) -> Int {
        let c = calendar.dateComponents([.year, .month], from: asOf)
        let y = c.year ?? 0
        return c.month == 1 ? y - 1 : y
    }

    /// 홈 배너를 띄우는 시기 (12월·1월)
    static func isSeason(asOf: Date = Date(), calendar: Calendar = .current) -> Bool {
        let m = calendar.component(.month, from: asOf)
        return m == 12 || m == 1
    }

    /// [연초, 다음 해 연초)
    static func yearBounds(_ year: Int, calendar: Calendar = .current) -> (start: Date, end: Date) {
        let start = calendar.date(from: DateComponents(year: year, month: 1, day: 1)) ?? .distantPast
        let end = calendar.date(from: DateComponents(year: year + 1, month: 1, day: 1)) ?? .distantFuture
        return (start, end)
    }

    /// - Parameters:
    ///   - records: 차량의 기록. 다른 해의 기록이 섞여 있어도 해당 연도만 골라 쓴다.
    ///   - asOf: 계산 시점. 올해 결산이면 이 시점까지만 집계한다.
    static func make(year: Int, vehicle: Vehicle, records: [VaultRecord],
                     asOf: Date = Date(), calendar: Calendar = .current) -> YearRecap {
        let bounds = yearBounds(year, calendar: calendar)
        let isCurrentYear = asOf >= bounds.start && asOf < bounds.end
        // 지난 해면 그 해의 마지막 순간까지, 올해면 지금까지
        let periodEnd = isCurrentYear ? asOf : bounds.end.addingTimeInterval(-1)

        let inYear = records
            .filter { $0.occurredAt >= bounds.start && $0.occurredAt <= periodEnd }
            .sorted { $0.occurredAt < $1.occurredAt }

        var charge = 0, fuel = 0, maint = 0, other = 0, spendCount = 0
        var monthly = [Int](repeating: 0, count: 12)
        for r in inYear {
            guard let amount = r.amountWon, amount > 0 else { continue }
            spendCount += 1
            switch r.kind {
            case .charge: charge += amount
            case .fuel: fuel += amount
            case .maintenance: maint += amount
            case .drive: other += amount
            }
            let m = calendar.component(.month, from: r.occurredAt)
            if (1...12).contains(m) { monthly[m - 1] += amount }
        }

        let distance = Self.distance(inYear: inYear, vehicle: vehicle, bounds: bounds,
                                     periodEnd: periodEnd, isCurrentYear: isCurrentYear)
        let costPerKm = Self.costPerKm(inYear: inYear, distance: distance)

        return YearRecap(
            year: year, periodStart: bounds.start, periodEnd: periodEnd,
            recordCount: inYear.count, spendRecordCount: spendCount,
            totalSpend: charge + fuel + maint + other,
            chargeSpend: charge, fuelSpend: fuel, maintenanceSpend: maint, otherSpend: other,
            monthlySpend: monthly, distance: distance, costPerKm: costPerKm,
            chargeMix: Self.chargeMix(inYear)
        )
    }

    // ── 주행거리 ─────────────────────────────────────

    /// 1순위: 누적 주행거리 차이 — 그 해 가장 이른 주행거리 값(기록 또는 그 해에 시작한 계약의 시작 주행거리)부터
    /// 가장 최근 값(올해면 차량의 현재 주행거리)까지. 연초 값이 아닐 수 있어 기준일을 함께 돌려준다.
    /// 2순위: 주행 기록의 거리 합계. 둘 다 없으면 nil.
    private static func distance(inYear: [VaultRecord], vehicle: Vehicle,
                                 bounds: (start: Date, end: Date), periodEnd: Date,
                                 isCurrentYear: Bool) -> Distance? {
        var readings: [(date: Date, km: Int)] = inYear.compactMap { r in
            guard let km = r.odometerKm, km > 0 else { return nil }
            return (r.occurredAt, km)
        }
        if let s = vehicle.contractStart, let day = Vehicle.parseDay(s),
           day >= bounds.start, day <= periodEnd, let startKm = vehicle.odometerStartKm {
            readings.append((day, startKm))
        }
        if isCurrentYear, vehicle.odometerKm > 0 {
            readings.append((periodEnd, vehicle.odometerKm))
        }
        readings.sort { $0.date < $1.date }

        if let first = readings.first, let last = readings.last,
           last.date > first.date, last.km > first.km {
            return Distance(km: last.km - first.km, basis: .odometer(since: first.date, until: last.date))
        }

        let driven = inYear.filter { $0.kind == .drive }.reduce(0.0) { $0 + ($1.distanceKm ?? 0) }
        if driven >= 1 {
            return Distance(km: Int(driven.rounded()), basis: .driveRecords)
        }
        return nil
    }

    /// 주행거리를 잰 구간과 같은 구간의 지출만 나눈다 (연초 이전 구간의 지출이 섞이지 않게).
    /// 주행 기록 합계 기준일 때는 기록이 빠진 주행이 많을 수 있어 계산하지 않는다.
    private static func costPerKm(inYear: [VaultRecord], distance: Distance?) -> Int? {
        guard let distance, distance.km >= minKmForCostPerKm,
              case let .odometer(since, until) = distance.basis else { return nil }
        let spend = inYear
            .filter { $0.occurredAt >= since && $0.occurredAt <= until }
            .reduce(0) { $0 + max(0, $1.amountWon ?? 0) }
        guard spend > 0 else { return nil }
        return Int((Double(spend) / Double(distance.km)).rounded())
    }

    // ── 충전 유형 ─────────────────────────────────────

    enum ChargeType { case supercharger, slow, other }

    /// 슈퍼차저 판별은 충전 리포트(ChargingReportView)와 같은 규칙: 제목·장소에 슈퍼차저, 또는 테슬라 임포트 태그.
    /// 완속은 수동 입력 시 고른 충전 속도가 제목에 남는 것("완속충전")으로 판별.
    static func chargeType(of r: VaultRecord) -> ChargeType {
        let location = (r.location ?? "").lowercased()
        let tag = (r.tag ?? "").lowercased()
        if r.title.contains("슈퍼차저") || location.contains("슈퍼차저")
            || location.contains("supercharger") || tag.contains("tesla") {
            return .supercharger
        }
        if r.title.contains("완속") { return .slow }
        return .other
    }

    private static func chargeMix(_ inYear: [VaultRecord]) -> ChargeMix? {
        var sc = 0, slow = 0, other = 0
        for r in inYear where r.kind == .charge {
            switch chargeType(of: r) {
            case .supercharger: sc += 1
            case .slow: slow += 1
            case .other: other += 1
            }
        }
        guard sc + slow > 0 else { return nil }
        return ChargeMix(supercharger: sc, slow: slow, other: other)
    }
}
