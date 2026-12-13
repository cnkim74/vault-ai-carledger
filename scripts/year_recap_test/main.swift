import Foundation

// YearRecap 계산 검증 — 샘플 값으로 기대 결과를 확인한다.
// 실행: scripts/test_year_recap.sh

var cal = Calendar(identifier: .gregorian)
cal.timeZone = TimeZone(identifier: "Asia/Seoul")!

func day(_ y: Int, _ m: Int, _ d: Int, _ h: Int = 12) -> Date {
    cal.date(from: DateComponents(year: y, month: m, day: d, hour: h))!
}

func rec(_ kind: RecordKind, _ date: Date, won: Int? = nil, title: String = "",
         km: Double? = nil, odo: Int? = nil, location: String? = nil, tag: String? = nil) -> VaultRecord {
    VaultRecord(id: UUID(), kind: kind, title: title, occurredAt: date, amountWon: won,
                distanceKm: km, durationMin: nil, location: location, tag: tag,
                aiLogged: false, odometerKm: odo)
}

func car(odometer: Int = 0, fuel: String = "전기차", contractStart: String? = nil, startKm: Int? = nil) -> Vehicle {
    Vehicle(id: UUID(), name: "테스트", plate: nil, fuelType: fuel, battery: 80,
            odometerKm: odometer, odometerStartKm: startKm, leaseLimitKm: nil, leaseDrivenKm: nil,
            ownership: .purchase, maker: nil, model: nil, year: nil, purchasePriceWon: nil,
            monthlyFeeWon: nil, contractStart: contractStart, contractEnd: nil)
}

var failures = 0
var checks = 0
func expect<T: Equatable>(_ got: T, _ want: T, _ what: String, line: Int = #line) {
    checks += 1
    if got != want {
        failures += 1
        print("  ✗ \(what): got \(got), want \(want) (line \(line))")
    }
}
func section(_ name: String) { print("• \(name)") }

let asOf = day(2026, 12, 13, 18)

section("기록 없음 → 빈 결산")
do {
    let r = YearRecap.make(year: 2026, vehicle: car(), records: [], asOf: asOf, calendar: cal)
    expect(r.isEmpty, true, "isEmpty")
    expect(r.hasSpend, false, "hasSpend")
    expect(r.totalSpend, 0, "totalSpend")
    expect(r.topMonth == nil, true, "topMonth nil")
    expect(r.distance, nil, "distance nil")
    expect(r.costPerKm, nil, "costPerKm nil")
    expect(r.chargeMix, nil, "chargeMix nil")
}

section("지출 합계·항목별·가장 큰 달")
do {
    let records = [
        rec(.charge, day(2026, 1, 5), won: 30_000, title: "슈퍼차저 강남"),
        rec(.charge, day(2026, 3, 9), won: 12_000, title: "완속충전"),
        rec(.charge, day(2026, 3, 20), won: nil, title: "고속충전"),        // 금액 없음
        rec(.fuel, day(2026, 3, 21), won: 50_000),
        rec(.maintenance, day(2026, 7, 2), won: 180_000, title: "타이어 교체"),
        rec(.drive, day(2026, 7, 3), won: 4_500, title: "통행료"),
        rec(.charge, day(2026, 7, 4), won: 0),                              // 0원은 지출 기록으로 치지 않음
        rec(.charge, day(2025, 12, 31, 23), won: 99_000),                   // 지난해 → 제외
        rec(.charge, day(2026, 12, 14), won: 77_000),                       // asOf 이후 → 제외
    ]
    let r = YearRecap.make(year: 2026, vehicle: car(), records: records, asOf: asOf, calendar: cal)
    expect(r.recordCount, 7, "recordCount")
    expect(r.spendRecordCount, 5, "spendRecordCount")
    expect(r.chargeSpend, 42_000, "chargeSpend")
    expect(r.fuelSpend, 50_000, "fuelSpend")
    expect(r.energySpend, 92_000, "energySpend")
    expect(r.maintenanceSpend, 180_000, "maintenanceSpend")
    expect(r.otherSpend, 4_500, "otherSpend")
    expect(r.totalSpend, 276_500, "totalSpend")
    expect(r.monthlySpend, [30_000, 0, 62_000, 0, 0, 0, 184_500, 0, 0, 0, 0, 0], "monthlySpend")
    expect(r.topMonth?.month, 7, "topMonth.month")
    expect(r.topMonth?.amount, 184_500, "topMonth.amount")
    expect(r.distance, nil, "주행거리 근거 없음")
    expect(r.costPerKm, nil, "km당 비용 없음")
}

section("가장 큰 달 동률이면 앞선 달")
do {
    let records = [rec(.fuel, day(2026, 9, 1), won: 10_000), rec(.fuel, day(2026, 4, 1), won: 10_000)]
    let r = YearRecap.make(year: 2026, vehicle: car(), records: records, asOf: asOf, calendar: cal)
    expect(r.topMonth?.month, 4, "topMonth.month")
}

section("주행거리: 누적 주행거리 차이 + 같은 구간 지출로 km당 비용")
do {
    let records = [
        rec(.charge, day(2026, 1, 10), won: 100_000),                       // 기준일 이전 → km당 비용에서 제외
        rec(.maintenance, day(2026, 3, 1), won: 60_000, odo: 20_000),       // 첫 주행거리 값
        rec(.charge, day(2026, 6, 1), won: 40_000, odo: 23_000),
        rec(.charge, day(2026, 11, 1), won: 50_000),
    ]
    let r = YearRecap.make(year: 2026, vehicle: car(odometer: 25_000), records: records, asOf: asOf, calendar: cal)
    expect(r.distance?.km, 5_000, "distance.km")
    expect(r.distance?.basis, .odometer(since: day(2026, 3, 1), until: asOf), "distance.basis")
    expect(r.totalSpend, 250_000, "totalSpend")
    expect(r.costPerKm, 30, "costPerKm = (60,000+40,000+50,000) / 5,000")
}

section("주행거리: 올해 시작한 계약의 시작 주행거리가 기준")
do {
    let v = car(odometer: 8_200, contractStart: "2026-02-01", startKm: 200)
    let r = YearRecap.make(year: 2026, vehicle: v, records: [rec(.charge, day(2026, 5, 1), won: 16_000)],
                           asOf: asOf, calendar: cal)
    expect(r.distance?.km, 8_000, "distance.km")
    expect(r.costPerKm, 2, "costPerKm = 16,000 / 8,000")
}

section("주행거리: 지난해 계약은 기준으로 쓰지 않음, 현재 값만 있으면 계산 불가")
do {
    let v = car(odometer: 30_000, contractStart: "2025-06-01", startKm: 0)
    let r = YearRecap.make(year: 2026, vehicle: v, records: [rec(.charge, day(2026, 5, 1), won: 16_000)],
                           asOf: asOf, calendar: cal)
    expect(r.distance, nil, "distance nil")
    expect(r.costPerKm, nil, "costPerKm nil")
}

section("주행거리: 100km 미만이면 km당 비용 생략, 역행 값이면 주행거리 없음")
do {
    let short = YearRecap.make(year: 2026, vehicle: car(odometer: 10_050),
                               records: [rec(.charge, day(2026, 12, 1), won: 9_000, odo: 10_000)],
                               asOf: asOf, calendar: cal)
    expect(short.distance?.km, 50, "distance.km")
    expect(short.costPerKm, nil, "costPerKm nil")

    let backwards = YearRecap.make(year: 2026, vehicle: car(odometer: 9_000),
                                   records: [rec(.charge, day(2026, 12, 1), won: 9_000, odo: 10_000)],
                                   asOf: asOf, calendar: cal)
    expect(backwards.distance, nil, "distance nil")
}

section("주행거리: 주행 기록 합계로 대체, km당 비용은 내지 않음")
do {
    let records = [
        rec(.drive, day(2026, 4, 1), km: 120.4),
        rec(.drive, day(2026, 4, 2), km: 80.3),
        rec(.fuel, day(2026, 4, 3), won: 70_000),
    ]
    let r = YearRecap.make(year: 2026, vehicle: car(), records: records, asOf: asOf, calendar: cal)
    expect(r.distance, YearRecap.Distance(km: 201, basis: .driveRecords), "distance")
    expect(r.costPerKm, nil, "costPerKm nil")
}

section("충전 유형 비중")
do {
    let records = [
        rec(.charge, day(2026, 2, 1), title: "슈퍼차저"),
        rec(.charge, day(2026, 2, 2), title: "충전 · 42kWh", tag: "Tesla"),
        rec(.charge, day(2026, 2, 3), title: "충전", location: "Seoul Supercharger"),
        rec(.charge, day(2026, 2, 4), title: "완속충전"),
        rec(.charge, day(2026, 2, 5), title: "고속충전"),
        rec(.fuel, day(2026, 2, 6), title: "슈퍼차저 옆 주유소"),             // 충전이 아니면 제외
    ]
    let r = YearRecap.make(year: 2026, vehicle: car(), records: records, asOf: asOf, calendar: cal)
    expect(r.chargeMix, YearRecap.ChargeMix(supercharger: 3, slow: 1, other: 1), "chargeMix")
    expect(r.chargeMix?.percent(3), 60, "슈퍼차저 60%")
    expect(r.chargeMix?.percent(1), 20, "완속 20%")

    let unknownOnly = YearRecap.make(year: 2026, vehicle: car(),
                                     records: [rec(.charge, day(2026, 2, 5), title: "고속충전")],
                                     asOf: asOf, calendar: cal)
    expect(unknownOnly.chargeMix, nil, "분류된 충전이 없으면 nil")
}

section("지난 해 결산(1월에 보는 경우): 그 해 전체, 현재 주행거리는 쓰지 않음")
do {
    let jan = day(2027, 1, 10)
    expect(YearRecap.featuredYear(asOf: jan, calendar: cal), 2026, "featuredYear(1월)")
    expect(YearRecap.featuredYear(asOf: asOf, calendar: cal), 2026, "featuredYear(12월)")
    expect(YearRecap.featuredYear(asOf: day(2026, 6, 1), calendar: cal), 2026, "featuredYear(6월)")
    expect(YearRecap.isSeason(asOf: jan, calendar: cal), true, "isSeason(1월)")
    expect(YearRecap.isSeason(asOf: asOf, calendar: cal), true, "isSeason(12월)")
    expect(YearRecap.isSeason(asOf: day(2026, 6, 1), calendar: cal), false, "isSeason(6월)")

    let records = [
        rec(.charge, day(2026, 2, 1), won: 10_000, odo: 1_000),
        rec(.charge, day(2026, 12, 31, 23), won: 20_000, odo: 9_000),
        rec(.charge, day(2027, 1, 2), won: 55_000, odo: 9_300),             // 다음 해 → 제외
    ]
    let r = YearRecap.make(year: 2026, vehicle: car(odometer: 9_500), records: records, asOf: jan, calendar: cal)
    expect(r.recordCount, 2, "recordCount")
    expect(r.totalSpend, 30_000, "totalSpend")
    expect(r.distance?.km, 8_000, "distance.km (9,000 − 1,000)")
    expect(r.costPerKm, 4, "costPerKm = 30,000 / 8,000 ≈ 3.75 → 4")
    expect(cal.component(.year, from: r.periodEnd), 2026, "periodEnd는 2026년")
}

print(failures == 0 ? "PASS — \(checks)개 확인" : "FAIL — \(failures)/\(checks)개 실패")
exit(failures == 0 ? 0 : 1)
