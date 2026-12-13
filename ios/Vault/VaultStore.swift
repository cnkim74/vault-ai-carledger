import Foundation

/// Supabase(PostgREST)에서 차량/기록을 읽고 쓰는 스토어.
/// Secrets가 비어 있거나 요청이 실패하면 목업 데이터로 동작한다.
/// 다중 차량: vehicles 배열 + 선택된 차량(selectedVehicleID, UserDefaults 영속화).
@MainActor
final class VaultStore: ObservableObject {
    @Published var vehicles: [Vehicle] = []
    @Published var records: [VaultRecord] = []
    @Published var live = false
    /// 최초 로드 시도 완료 여부 (완료 전엔 목업/온보딩 대신 로딩 표시)
    @Published var loadedOnce = false
    @Published var selectedVehicleID: UUID?
    @Published var monthlySpend: MonthlySpend?
    /// 월 지출 집계 상태. `monthlySpend`가 nil일 때 로딩 중인지 조회 실패인지 구분한다
    /// (값이 없을 때 화면이 임의의 숫자 대신 상태를 보여 주도록).
    enum SpendState { case loading, loaded, failed }
    @Published var spendState: SpendState = .loading
    /// 테슬라 동기화 시 갱신되는 실시간 상태 (운행/주차/충전). 마지막 값을 저장해 재실행 시에도 배지 유지.
    @Published var liveStatus: VehicleLiveStatus? {
        didSet {
            if let s = liveStatus { UserDefaults.standard.set(s.rawValue, forKey: Self.liveStatusKey) }
            else { UserDefaults.standard.removeObject(forKey: Self.liveStatusKey) }
        }
    }
    private static let liveStatusKey = "vault.liveStatus"

    /// 테슬라 동기화 시 갱신되는 현재 위치 주소 (역지오코딩). 재실행 시에도 유지.
    @Published var liveLocationAddress: String? {
        didSet {
            if let a = liveLocationAddress { UserDefaults.standard.set(a, forKey: Self.liveAddrKey) }
            else { UserDefaults.standard.removeObject(forKey: Self.liveAddrKey) }
        }
    }
    private static let liveAddrKey = "vault.liveAddr"

    /// 마지막 실시간 갱신 시각 (배지·위치가 언제 기준인지 표시용)
    @Published var liveFetchedAt: Date? {
        didSet {
            if let d = liveFetchedAt { UserDefaults.standard.set(d.timeIntervalSince1970, forKey: Self.liveTimeKey) }
            else { UserDefaults.standard.removeObject(forKey: Self.liveTimeKey) }
        }
    }
    private static let liveTimeKey = "vault.liveTime"
    /// 단골 센터
    @Published var places: [ServicePlace] = []

    private static let selectedKey = "vault.selectedVehicleID"

    init() {
        if let raw = UserDefaults.standard.string(forKey: Self.selectedKey) {
            selectedVehicleID = UUID(uuidString: raw)
        }
        if let s = UserDefaults.standard.string(forKey: Self.liveStatusKey) {
            liveStatus = VehicleLiveStatus(rawValue: s)
        }
        liveLocationAddress = UserDefaults.standard.string(forKey: Self.liveAddrKey)
        let t = UserDefaults.standard.double(forKey: Self.liveTimeKey)
        if t > 0 { liveFetchedAt = Date(timeIntervalSince1970: t) }
    }

    /// 현재 선택된 차량 (없으면 첫 번째)
    var vehicle: Vehicle {
        vehicles.first(where: { $0.id == selectedVehicleID }) ?? vehicles.first ?? MockData.vehicle
    }

    func load() async {
        defer { loadedOnce = true }
        guard let base = Secrets.supabaseURL, let key = Secrets.supabaseKey, !key.isEmpty else {
            spendState = .failed   // 서버 설정이 없으면 읽을 수 없다 — 로딩 표시로 남기지 않는다
            return
        }

        do {
            let fetched: [Vehicle] = try await fetch(
                base: base, key: key,
                path: "rest/v1/vehicles",
                query: [
                    URLQueryItem(name: "select", value: "*"),
                    URLQueryItem(name: "order", value: "created_at"),
                ]
            )
            live = true   // 연결 성공 (신규 사용자라 빈 결과여도 연결됨)
            #if DEBUG
            // 결산 화면 확인용: 차량이 없는 시뮬레이터에서 메모리에만 샘플 차량을 둔다 (서버 저장 없음)
            if fetched.isEmpty, ProcessInfo.processInfo.environment["RECAP_SAMPLE"] != nil {
                let sample = YearRecapSample.vehicle(from: MockData.vehicle)
                vehicles = [sample]; records = []; selectedVehicleID = sample.id
                // 지출 카드 상태 확인용: SPEND_SAMPLE=loading|failed|empty, 없으면 샘플 기록 집계
                switch ProcessInfo.processInfo.environment["SPEND_SAMPLE"] {
                case "loading": monthlySpend = nil; spendState = .loading
                case "failed": monthlySpend = nil; spendState = .failed
                case "empty": monthlySpend = MonthlySpend.aggregate([]); spendState = .loaded
                default:
                    let year = Calendar.current.component(.year, from: Date())
                    monthlySpend = MonthlySpend.aggregate(YearRecapSample.records(year: year)); spendState = .loaded
                }
                return
            }
            #endif
            if fetched.isEmpty {
                // 신규 사용자: 모든 데이터 초기화 (목업·약정·지출 제거)
                vehicles = []; records = []; monthlySpend = nil; liveStatus = nil; liveLocationAddress = nil; liveFetchedAt = nil; selectedVehicleID = nil
                spendState = .loaded   // 조회는 끝났고 집계할 차량이 없다 (로딩 표시로 남기지 않는다)
                return
            }

            vehicles = fetched
            if selectedVehicleID == nil || !fetched.contains(where: { $0.id == selectedVehicleID }) {
                selectedVehicleID = fetched.first?.id
            }
            try await loadRecords()
        } catch {
            print("[VaultStore] Supabase load failed: \(error)")
            // 이전에 불러온 값이 있으면 그대로 두고, 없을 때만 실패로 표시
            if monthlySpend == nil { spendState = .failed }
        }
    }

    /// 지출 조회 실패 후 다시 시도
    func retryLoad() async {
        if monthlySpend == nil { spendState = .loading }
        await load()
    }

    /// 차량 전환 — 선택을 영속화하고 해당 차량의 기록을 다시 불러온다.
    func select(_ id: UUID) {
        guard id != selectedVehicleID else { return }
        selectedVehicleID = id
        UserDefaults.standard.set(id.uuidString, forKey: Self.selectedKey)
        // 이전 차량의 지출이 새 차량 것처럼 보이지 않게 비우고 다시 읽는다
        monthlySpend = nil
        spendState = .loading
        Task {
            do { try await loadRecords() }
            catch { if monthlySpend == nil { spendState = .failed } }
        }
    }

    private func loadRecords() async throws {
        guard let base = Secrets.supabaseURL, let key = Secrets.supabaseKey else { return }
        let recs: [VaultRecord] = try await fetch(
            base: base, key: key,
            path: "rest/v1/records",
            query: [
                URLQueryItem(name: "select", value: "*"),
                URLQueryItem(name: "vehicle_id", value: "eq.\(vehicle.id.uuidString.lowercased())"),
                URLQueryItem(name: "order", value: "occurred_at.desc"),
                URLQueryItem(name: "limit", value: "2000"),
            ]
        )
        records = recs
        try await loadSpend()
    }

    /// 선택된 차량의 한 해 기록 전체 (연간 결산용).
    /// `records`는 최근 기록 위주로 잘릴 수 있어, 연도 범위로 따로 페이지를 넘기며 읽는다.
    /// 서버에 연결할 수 없거나 실패하면 nil.
    func fetchRecords(year: Int) async -> [VaultRecord]? {
        guard let base = Secrets.supabaseURL, let key = Secrets.supabaseKey, !key.isEmpty, !vehicles.isEmpty else { return nil }
        let bounds = YearRecap.yearBounds(year)
        let iso = ISO8601DateFormatter()
        let vehicleID = vehicle.id.uuidString.lowercased()
        let pageSize = 1000
        var all: [VaultRecord] = []
        do {
            for page in 0..<20 {
                let rows: [VaultRecord] = try await fetch(
                    base: base, key: key,
                    path: "rest/v1/records",
                    query: [
                        URLQueryItem(name: "select", value: "*"),
                        URLQueryItem(name: "vehicle_id", value: "eq.\(vehicleID)"),
                        URLQueryItem(name: "occurred_at", value: "gte.\(iso.string(from: bounds.start))"),
                        URLQueryItem(name: "occurred_at", value: "lt.\(iso.string(from: bounds.end))"),
                        URLQueryItem(name: "order", value: "occurred_at.asc,id.asc"),
                        URLQueryItem(name: "limit", value: "\(pageSize)"),
                        URLQueryItem(name: "offset", value: "\(page * pageSize)"),
                    ]
                )
                all += rows
                if rows.count < pageSize { break }
            }
            return all
        } catch {
            print("[VaultStore] year records load failed: \(error)")
            return nil
        }
    }

    /// 이번 달·지난달 지출을 실제 기록에서 집계.
    private func loadSpend() async throws {
        guard let base = Secrets.supabaseURL, let key = Secrets.supabaseKey else { return }

        let cal = Calendar(identifier: .gregorian)
        let now = Date()
        let startThis = cal.date(from: cal.dateComponents([.year, .month], from: now)) ?? now
        let startPrev = cal.date(byAdding: .month, value: -1, to: startThis) ?? startThis
        let iso = ISO8601DateFormatter()

        let recs: [VaultRecord] = try await fetch(
            base: base, key: key,
            path: "rest/v1/records",
            query: [
                URLQueryItem(name: "select", value: "*"),
                URLQueryItem(name: "vehicle_id", value: "eq.\(vehicle.id.uuidString.lowercased())"),
                URLQueryItem(name: "occurred_at", value: "gte.\(iso.string(from: startPrev))"),
                URLQueryItem(name: "order", value: "occurred_at.desc"),
                URLQueryItem(name: "limit", value: "500"),
            ]
        )

        monthlySpend = MonthlySpend.aggregate(recs, asOf: now, calendar: cal)
        spendState = .loaded
    }

    // ── 기록 추가 ─────────────────────────────────────

    struct RecordInsert: Encodable {
        let vehicle_id: String
        let kind: String
        let title: String
        let occurred_at: String
        let amount_won: Int?
        let distance_km: Double?
        let duration_min: Int?
        let location: String?
        let tag: String?
        let ai_logged: Bool
        let odometer_km: Int?

        enum CodingKeys: String, CodingKey {
            case vehicle_id, kind, title, occurred_at, amount_won, distance_km
            case duration_min, location, tag, ai_logged, odometer_km
        }
        // 벌크(배열) 삽입 시 모든 행의 키가 동일해야 함 → nil도 null로 명시 인코딩
        func encode(to encoder: Encoder) throws {
            var c = encoder.container(keyedBy: CodingKeys.self)
            try c.encode(vehicle_id, forKey: .vehicle_id)
            try c.encode(kind, forKey: .kind)
            try c.encode(title, forKey: .title)
            try c.encode(occurred_at, forKey: .occurred_at)
            try c.encode(amount_won, forKey: .amount_won)
            try c.encode(distance_km, forKey: .distance_km)
            try c.encode(duration_min, forKey: .duration_min)
            try c.encode(location, forKey: .location)
            try c.encode(tag, forKey: .tag)
            try c.encode(ai_logged, forKey: .ai_logged)
            try c.encode(odometer_km, forKey: .odometer_km)
        }
    }

    /// 새 기록을 Supabase에 저장하고 목록을 새로고침한다.
    func addRecord(
        kind: RecordKind, title: String,
        amountWon: Int? = nil, distanceKm: Double? = nil, durationMin: Int? = nil,
        location: String? = nil, tag: String? = nil
    ) async throws {
        let iso = ISO8601DateFormatter()
        let body = RecordInsert(
            vehicle_id: vehicle.id.uuidString.lowercased(),
            kind: kind.rawValue,
            title: title,
            occurred_at: iso.string(from: Date()),
            amount_won: amountWon,
            distance_km: distanceKm,
            duration_min: durationMin,
            location: location,
            tag: tag,
            ai_logged: false,
            odometer_km: vehicle.odometerKm    // 기록 시점 주행거리 (정비 주기 계산용)
        )
        try await send(method: "POST", path: "rest/v1/records", query: [], body: body)
        await load()
    }

    /// 파일·사진에서 파싱한 여러 기록을 한 번에 등록 (각 기록의 날짜 지정).
    struct BulkRecord {
        var kind: RecordKind
        var title: String
        var occurredAt: Date
        var amountWon: Int?
        var location: String?
    }
    @discardableResult
    func addRecordsBatch(_ items: [BulkRecord]) async throws -> Int {
        guard !items.isEmpty else { return 0 }
        let iso = ISO8601DateFormatter()
        let rows = items.map { r in
            RecordInsert(
                vehicle_id: vehicle.id.uuidString.lowercased(),
                kind: r.kind.rawValue, title: r.title,
                occurred_at: iso.string(from: r.occurredAt),
                amount_won: r.amountWon, distance_km: nil, duration_min: nil,
                location: r.location, tag: L("가져오기"), ai_logged: false,
                odometer_km: nil
            )
        }
        try await send(method: "POST", path: "rest/v1/records", query: [], body: rows)
        await load()
        return rows.count
    }

    /// 기존 기록 수정 (모든 필드 덮어쓰기 · nil은 명시적으로 null 저장)
    func updateRecord(
        id: UUID, kind: RecordKind, title: String,
        amountWon: Int? = nil, distanceKm: Double? = nil, durationMin: Int? = nil,
        location: String? = nil, tag: String? = nil
    ) async throws {
        struct RecordPatch: Encodable {
            let kind: String, title: String
            let amount_won: Int?, duration_min: Int?
            let distance_km: Double?
            let location: String?, tag: String?
            enum CodingKeys: String, CodingKey {
                case kind, title, amount_won, distance_km, duration_min, location, tag
            }
            func encode(to encoder: Encoder) throws {
                var c = encoder.container(keyedBy: CodingKeys.self)
                try c.encode(kind, forKey: .kind)
                try c.encode(title, forKey: .title)
                try c.encode(amount_won, forKey: .amount_won)      // nil → null (값 지우기 반영)
                try c.encode(distance_km, forKey: .distance_km)
                try c.encode(duration_min, forKey: .duration_min)
                try c.encode(location, forKey: .location)
                try c.encode(tag, forKey: .tag)
            }
        }
        let body = RecordPatch(kind: kind.rawValue, title: title, amount_won: amountWon,
                               duration_min: durationMin, distance_km: distanceKm,
                               location: location, tag: tag)
        try await send(method: "PATCH", path: "rest/v1/records",
                       query: [URLQueryItem(name: "id", value: "eq.\(id.uuidString.lowercased())")],
                       body: body)
        await load()
    }

    // ── 단골 센터 ─────────────────────────────────────
    struct PlaceUpsert: Encodable {
        var name: String?
        var category: String?
        var address: String?
        var phone: String?
        var memo: String?
        var latitude: Double?
        var longitude: Double?
    }

    func loadPlaces() async {
        guard let base = Secrets.supabaseURL, let key = Secrets.supabaseKey, !key.isEmpty else { return }
        let rows: [ServicePlace]? = try? await fetch(
            base: base, key: key, path: "rest/v1/service_places",
            query: [URLQueryItem(name: "select", value: "*"),
                    URLQueryItem(name: "order", value: "created_at.desc")]
        )
        if let rows { places = rows }
    }

    func addPlace(_ p: PlaceUpsert) async throws {
        try await send(method: "POST", path: "rest/v1/service_places", query: [], body: p)
        await loadPlaces()
    }

    func updatePlace(id: UUID, _ p: PlaceUpsert) async throws {
        try await send(method: "PATCH", path: "rest/v1/service_places",
                       query: [URLQueryItem(name: "id", value: "eq.\(id.uuidString.lowercased())")], body: p)
        await loadPlaces()
    }

    func deletePlace(id: UUID) async throws {
        guard let base = Secrets.supabaseURL, let key = Secrets.supabaseKey, !key.isEmpty else {
            throw URLError(.userAuthenticationRequired)
        }
        var comps = URLComponents(url: base.appendingPathComponent("rest/v1/service_places"), resolvingAgainstBaseURL: false)!
        comps.queryItems = [URLQueryItem(name: "id", value: "eq.\(id.uuidString.lowercased())")]
        var req = URLRequest(url: comps.url!)
        req.httpMethod = "DELETE"
        applyHeaders(&req, apikey: key, bearer: await bearerToken(fallback: key))
        req.setValue("return=minimal", forHTTPHeaderField: "Prefer")
        _ = try await URLSession.shared.data(for: req)
        await loadPlaces()
    }

    /// 기록 삭제
    func deleteRecord(id: UUID) async throws {
        guard let base = Secrets.supabaseURL, let key = Secrets.supabaseKey, !key.isEmpty else {
            throw URLError(.userAuthenticationRequired)
        }
        var comps = URLComponents(url: base.appendingPathComponent("rest/v1/records"), resolvingAgainstBaseURL: false)!
        comps.queryItems = [URLQueryItem(name: "id", value: "eq.\(id.uuidString.lowercased())")]
        var req = URLRequest(url: comps.url!)
        req.httpMethod = "DELETE"
        applyHeaders(&req, apikey: key, bearer: await bearerToken(fallback: key))
        req.setValue("return=minimal", forHTTPHeaderField: "Prefer")
        let (_, resp) = try await URLSession.shared.data(for: req)
        guard let http = resp as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
            throw URLError(.badServerResponse)
        }
        await load()
    }

    // ── 차량 추가/수정 ─────────────────────────────────

    struct VehicleUpsert: Encodable {
        var name: String?
        var plate: String?
        var fuel_type: String?
        var battery: Int?
        var odometer_km: Int?
        var odometer_start_km: Int?
        var lease_limit_km: Int?
        var ownership: String?
        var maker: String?
        var model: String?
        var year: Int?
        var purchase_price_won: Int?
        var monthly_fee_won: Int?
        var contract_start: String?
        var contract_end: String?
        var category: String?
        var lease_over_fee_won: Int?
    }

    /// 새 차량을 등록하고 그 차량을 선택한다.
    func addVehicle(_ insert: VehicleUpsert) async throws {
        guard let base = Secrets.supabaseURL, let key = Secrets.supabaseKey, !key.isEmpty else {
            throw URLError(.userAuthenticationRequired)
        }
        var req = URLRequest(url: base.appendingPathComponent("rest/v1/vehicles"))
        req.httpMethod = "POST"
        applyHeaders(&req, apikey: key, bearer: await bearerToken(fallback: key))
        req.setValue("return=representation", forHTTPHeaderField: "Prefer")
        req.httpBody = try JSONEncoder().encode(insert)

        let (data, resp) = try await URLSession.shared.data(for: req)
        guard let http = resp as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
            throw URLError(.badServerResponse)
        }
        // 반환된 행에서 새 차량 id를 얻어 선택
        struct Row: Decodable { let id: UUID }
        if let rows = try? JSONDecoder().decode([Row].self, from: data), let new = rows.first {
            await load()
            select(new.id)
        } else {
            await load()
        }
    }

    /// 현재 선택된 차량 정보를 수정하고 새로고침한다. (nil 필드는 변경하지 않음)
    func updateVehicle(_ update: VehicleUpsert) async throws {
        try await send(
            method: "PATCH",
            path: "rest/v1/vehicles",
            query: [URLQueryItem(name: "id", value: "eq.\(vehicle.id.uuidString.lowercased())")],
            body: update
        )
        await load()
    }

    // ── 공통 헬퍼 ─────────────────────────────────────

    /// 개인 데이터 격리용 익명 세션. 있으면 그 토큰으로, 없으면 anon 키로 접근.
    weak var session: ConsumerSession?
    private func bearerToken(fallback key: String) async -> String {
        (await session?.validToken()) ?? key
    }
    private func applyHeaders(_ req: inout URLRequest, apikey: String, bearer: String) {
        req.setValue(apikey, forHTTPHeaderField: "apikey")
        req.setValue("Bearer \(bearer)", forHTTPHeaderField: "Authorization")
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
    }

    private func send<B: Encodable>(method: String, path: String, query: [URLQueryItem], body: B) async throws {
        guard let base = Secrets.supabaseURL, let key = Secrets.supabaseKey, !key.isEmpty else {
            throw URLError(.userAuthenticationRequired)
        }
        let bearer = await bearerToken(fallback: key)
        var comps = URLComponents(url: base.appendingPathComponent(path), resolvingAgainstBaseURL: false)!
        if !query.isEmpty { comps.queryItems = query }
        var req = URLRequest(url: comps.url!)
        req.httpMethod = method
        req.setValue(key, forHTTPHeaderField: "apikey")
        req.setValue("Bearer \(bearer)", forHTTPHeaderField: "Authorization")
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue("return=minimal", forHTTPHeaderField: "Prefer")
        req.httpBody = try JSONEncoder().encode(body)

        let (data, resp) = try await URLSession.shared.data(for: req)
        guard let http = resp as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
            let code = (resp as? HTTPURLResponse)?.statusCode ?? -1
            let msg = String(data: data, encoding: .utf8) ?? ""
            throw NSError(domain: "Supabase", code: code,
                          userInfo: [NSLocalizedDescriptionKey: "서버 오류 \(code) \(msg.prefix(140))"])
        }
    }

    private func fetch<T: Decodable>(base: URL, key: String, path: String, query: [URLQueryItem]) async throws -> T {
        let bearer = await bearerToken(fallback: key)
        var comps = URLComponents(url: base.appendingPathComponent(path), resolvingAgainstBaseURL: false)!
        comps.queryItems = query
        var req = URLRequest(url: comps.url!)
        req.setValue(key, forHTTPHeaderField: "apikey")
        req.setValue("Bearer \(bearer)", forHTTPHeaderField: "Authorization")

        let (data, resp) = try await URLSession.shared.data(for: req)
        guard let http = resp as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
            throw URLError(.badServerResponse)
        }

        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .custom { d in
            let s = try d.singleValueContainer().decode(String.self)
            if let date = Self.parseTimestamp(s) { return date }
            throw DecodingError.dataCorrupted(.init(codingPath: d.codingPath, debugDescription: "Unparsable date: \(s)"))
        }
        return try decoder.decode(T.self, from: data)
    }

    /// PostgREST timestamptz: 소수점 자릿수가 0~6자리로 다양해서 유연하게 파싱
    private static func parseTimestamp(_ s: String) -> Date? {
        let isoFrac = ISO8601DateFormatter()
        isoFrac.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        if let d = isoFrac.date(from: s) { return d }

        let iso = ISO8601DateFormatter()
        iso.formatOptions = [.withInternetDateTime]
        if let d = iso.date(from: s) { return d }

        // 마이크로초(6자리) 등 — 소수부 제거 후 재시도
        if let dotIdx = s.firstIndex(of: ".") {
            let head = String(s[..<dotIdx])
            let tail = s[dotIdx...].drop(while: { $0 == "." || $0.isNumber })
            return iso.date(from: head + tail)
        }
        return nil
    }
}
