import SwiftUI
import PhotosUI

/// 차고 탭 — 차량 목록(전환) + 대표 차량 카드 + 정보 수정/추가
struct GarageView: View {
    @ObservedObject var store: VaultStore
    var consumer: ConsumerSession? = nil
    @StateObject private var tesla = TeslaService()
    @StateObject private var premium = PremiumStore()
    @StateObject private var resale = ResaleService()
    @State private var showOBDGuide = false
    @State private var showPlaces = false
    @State private var showPaywall = false
    @State private var carImage: UIImage?
    @State private var showPhotoDialog = false
    @State private var showPicker = false
    @State private var photoItem: PhotosPickerItem?
    @State private var showEdit = false
    @State private var showAdd = false
    @State private var showLocation = false

    private var v: Vehicle { store.vehicle }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                HStack(alignment: .firstTextBaseline) {
                    Text("차고")
                        .font(pd(22, .black))
                        .kerning(1)
                    Spacer()
                    Button {
                        // 무료는 1대까지. 2대째부터 프리미엄.
                        if !premium.isPremium && store.vehicles.count >= 1 { showPaywall = true }
                        else { showAdd = true }
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: (!premium.isPremium && store.vehicles.count >= 1) ? "crown.fill" : "plus")
                                .font(.system(size: 11, weight: .semibold))
                            Text("차량 추가")
                                .font(pd(12, .semibold))
                        }
                        .foregroundStyle(Theme.gold)
                        .padding(.horizontal, 11)
                        .padding(.vertical, 6)
                        .overlay(Capsule().stroke(Theme.gold.opacity(0.4), lineWidth: 1))
                    }
                }
                .padding(.horizontal, 20)
                .padding(.top, 8)

                // 차량 전환 목록 (2대 이상일 때)
                if store.vehicles.count > 1 {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(store.vehicles) { veh in
                                vehicleChip(veh)
                            }
                        }
                        .padding(.horizontal, 16)
                    }
                    .padding(.top, 12)
                }

                vehicleCard
                    .padding(.horizontal, 16)
                    .padding(.top, 14)

                infoSection
                    .padding(.horizontal, 16)
                    .padding(.top, 12)

                Button {
                    showEdit = true
                } label: {
                    Text("차량 정보 수정")
                        .font(pd(14, .semibold))
                        .foregroundStyle(Theme.ink)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(Theme.goldGradient)
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                }
                .padding(.horizontal, 16)
                .padding(.top, 16)

                // 테슬라 연결 (전기차) — 배터리·주행거리 동기화
                // (충전 이력 가져오기는 '기록 추가' 화면에서만 노출)
                if v.fuelType == FuelType.ev.rawValue {
                    teslaButton
                        .padding(.horizontal, 16)
                        .padding(.top, 10)

                    if let msg = tesla.message {
                        Text(msg).font(pd(12)).foregroundStyle(Theme.muted)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 16)
                            .padding(.top, 6)
                    }

                    if tesla.connected {
                        teslaExtraButton("차량 위치 보기", icon: "location.fill") { showLocation = true }
                    }
                }

                // OBD 동글 자동 연동 (브랜드 무관)
                obdButton
                    .padding(.horizontal, 16)
                    .padding(.top, 10)

                // 단골 센터 (정비소·서비스센터)
                placesButton
                    .padding(.horizontal, 16)
                    .padding(.top, 10)

                // 중고 시세 (제일 아래)
                resaleCard
                    .padding(.horizontal, 16)
                    .padding(.top, 12)

                Spacer(minLength: 24)
            }
        }
        .background(Theme.bgTop.ignoresSafeArea())
        .foregroundStyle(Theme.text)
        .photosPicker(isPresented: $showPicker, selection: $photoItem, matching: .images)
        .onChange(of: photoItem) { _, item in
            Task {
                if let data = try? await item?.loadTransferable(type: Data.self),
                   let img = UIImage(data: data) {
                    carImage = img
                    CarImageStore.save(img, for: v.id)
                }
            }
        }
        .onChange(of: store.vehicle.id) { _, newID in
            carImage = CarImageStore.load(for: newID) ?? envSampleImage()
            resale.reset()   // 차량 바뀌면 시세 초기화 → 새 차량으로 재조회
        }
        .sheet(isPresented: $showEdit) {
            VehicleEditView(store: store, mode: .edit)
        }
        .sheet(isPresented: $showAdd) {
            VehicleEditView(store: store, mode: .create)
        }
        .onAppear {
            carImage = CarImageStore.load(for: v.id) ?? envSampleImage()
            tesla.consumer = consumer   // 테슬라 함수 호출 시 사용자(uid) 식별용
        }
    }

    /// 스크린샷/테스트용: SAMPLE_CAR=red|blue|sky 일 때 샘플 이미지
    private func envSampleImage() -> UIImage? {
        guard let sample = ProcessInfo.processInfo.environment["SAMPLE_CAR"] else { return nil }
        return CarImageStore.sample("car-\(sample)")
    }

    // 중고 시세 (프리미엄 · AI 추정)
    private var resaleCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 6) {
                Image(systemName: "wonsign.circle.fill").font(.system(size: 13)).foregroundStyle(Theme.gold)
                Text("중고 시세").font(pd(13, .semibold))
                Spacer()
                if !premium.isPremium {
                    Image(systemName: "crown.fill").font(.system(size: 12)).foregroundStyle(Theme.gold)
                }
            }

            if !premium.isPremium {
                Button { showPaywall = true } label: {
                    Text("프리미엄으로 AI 추정 시세 확인")
                        .font(pd(12.5, .semibold)).foregroundStyle(Theme.ink)
                        .frame(maxWidth: .infinity).padding(.vertical, 11)
                        .background(Theme.goldGradient).clipShape(RoundedRectangle(cornerRadius: 12))
                }
            } else if let e = resale.estimate {
                VStack(spacing: 6) {
                    priceRow(L("최저"), e.low)
                    priceRow(L("평균"), e.avg, emphasized: true)
                    priceRow(L("최고"), e.high)
                }
                if let n = e.note, !n.isEmpty {
                    Text(n).font(pd(10.5)).foregroundStyle(Theme.muted)
                }
                Text("AI 추정치 · 실제 시세는 엔카·KB차차차에서 확인").font(pd(9.5)).foregroundStyle(Theme.muted2)
                Button { Task { await resale.fetch(vehicle: v) } } label: {
                    Text(resale.loading ? "조회 중…" : "다시 조회").font(pd(11)).foregroundStyle(Theme.muted)
                }.disabled(resale.loading)
            } else {
                Button { Task { await resale.fetch(vehicle: v) } } label: {
                    HStack(spacing: 8) {
                        if resale.loading { ProgressView().controlSize(.small).tint(Theme.gold) }
                        else { Image(systemName: "sparkles").font(.system(size: 13)) }
                        Text(resale.loading ? "시세 추정 중…" : "AI 시세 조회").font(pd(13, .semibold))
                    }
                    .foregroundStyle(Theme.gold)
                    .frame(maxWidth: .infinity).padding(.vertical, 11)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Theme.gold.opacity(0.4), lineWidth: 1))
                }
                .disabled(resale.loading)
                if let err = resale.error {
                    Text(err).font(pd(10.5)).foregroundStyle(.red)
                }
            }
        }
        .padding(EdgeInsets(top: 14, leading: 16, bottom: 14, trailing: 16))
        .background(Theme.card)
        .clipShape(RoundedRectangle(cornerRadius: 16))
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(Theme.cardBorder, lineWidth: 1))
        .sheet(isPresented: $showPaywall) { PaywallSheet(premium: premium) }
    }

    private func priceRow(_ label: String, _ manwon: Int, emphasized: Bool = false) -> some View {
        HStack {
            Text(label).font(pd(emphasized ? 12.5 : 12, emphasized ? .semibold : .regular))
                .foregroundStyle(emphasized ? Theme.text : Theme.muted)
            Spacer()
            Text(won(manwon * 10000))   // 만원 → 원
                .font(gm(emphasized ? 16 : 13, emphasized ? .bold : .medium))
                .foregroundStyle(emphasized ? Theme.gold : Theme.text)
        }
    }

    // 단골 센터 관리 버튼
    private var placesButton: some View {
        Button { showPlaces = true } label: {
            HStack(spacing: 8) {
                Image(systemName: "mappin.and.ellipse").font(.system(size: 14))
                VStack(alignment: .leading, spacing: 1) {
                    Text("단골 센터").font(pd(14, .semibold))
                    Text("정비소·서비스센터 · 전화·길찾기").font(pd(10)).foregroundStyle(Theme.muted)
                }
                Spacer()
                if !store.places.isEmpty {
                    Text("\(store.places.count)").font(pd(12, .semibold)).foregroundStyle(Theme.gold)
                }
                Image(systemName: "chevron.right").font(.system(size: 12)).foregroundStyle(Theme.muted)
            }
            .foregroundStyle(Theme.silver)
            .padding(.vertical, 12).padding(.horizontal, 14)
            .background(Theme.card)
            .clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Theme.cardBorder, lineWidth: 1))
        }
        .buttonStyle(.plain)
        .sheet(isPresented: $showPlaces) { ServicePlacesView(store: store) }
    }

    // OBD 동글 안내/연동 버튼
    private var obdButton: some View {
        Button {
            showOBDGuide = true
        } label: {
            HStack(spacing: 8) {
                Image(systemName: "car.rear.and.tire.marks").font(.system(size: 14))
                VStack(alignment: .leading, spacing: 1) {
                    Text("OBD 동글로 자동 연동").font(pd(14, .semibold))
                    Text("브랜드 무관 · 연료·주행·정비 자동 기록").font(pd(10)).foregroundStyle(Theme.muted)
                }
                Spacer()
                Image(systemName: "chevron.right").font(.system(size: 12)).foregroundStyle(Theme.muted)
            }
            .foregroundStyle(Theme.silver)
            .padding(.vertical, 12).padding(.horizontal, 14)
            .background(Theme.card)
            .clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Theme.cardBorder, lineWidth: 1))
        }
        .buttonStyle(.plain)
        .sheet(isPresented: $showOBDGuide) { OBDGuideView(premium: premium, store: store) }
        .sheet(isPresented: $showLocation) { VehicleLocationView(tesla: tesla, consumer: consumer) }
    }

    // 테슬라 부가 기능 버튼(주변 슈퍼차저·위치)
    private func teslaExtraButton(_ title: String, icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 8) {
                Image(systemName: icon).font(.system(size: 14))
                Text(L(title)).font(pd(13, .semibold))
                Spacer()
                Image(systemName: "chevron.right").font(.system(size: 11)).foregroundStyle(Theme.muted)
            }
            .foregroundStyle(Theme.gold)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 12).padding(.horizontal, 14)
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Theme.gold.opacity(0.4), lineWidth: 1))
        }
        .padding(.horizontal, 16).padding(.top, 8)
    }

    // 테슬라 연결/동기화 버튼 (자동 연동 = 프리미엄)
    private var teslaButton: some View {
        Button {
            if !premium.isPremium { showPaywall = true; return }
            Task {
                if !tesla.connected { await tesla.connect() }
                if tesla.connected { await tesla.sync(store: store) }
            }
        } label: {
            HStack(spacing: 8) {
                if tesla.connecting || tesla.syncing {
                    ProgressView().controlSize(.small).tint(Theme.silver)
                } else {
                    Image(systemName: !premium.isPremium ? "crown.fill" : (tesla.connected ? "arrow.triangle.2.circlepath" : "bolt.car.fill"))
                        .font(.system(size: 14))
                }
                Text(!premium.isPremium ? "테슬라 자동 연동 (프리미엄)"
                     : tesla.connecting ? "테슬라 로그인 중…"
                     : tesla.syncing ? "동기화 중…"
                     : tesla.connected ? "테슬라 동기화 (배터리·주행거리)"
                     : "테슬라 연결")
                    .font(pd(14, .semibold))
            }
            .foregroundStyle(!premium.isPremium ? Theme.gold : Theme.silver)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 13)
            .background(Theme.card)
            .clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Theme.cardBorder, lineWidth: 1))
        }
        .disabled(tesla.connecting || tesla.syncing)
    }

    // 차량 전환 칩
    private func vehicleChip(_ veh: Vehicle) -> some View {
        let selected = veh.id == v.id
        return Button {
            store.select(veh.id)
        } label: {
            HStack(spacing: 6) {
                Image(systemName: veh.vehicleCategory.icon)
                    .font(.system(size: 11))
                VStack(alignment: .leading, spacing: 1) {
                    Text(veh.name)
                        .font(pd(12, .semibold))
                        .lineLimit(1)
                    if let plate = veh.plate {
                        Text(plate)
                            .font(pd(9.5))
                            .foregroundStyle(selected ? Theme.ink.opacity(0.7) : Theme.muted)
                    }
                }
                if selected {
                    Image(systemName: "checkmark.circle.fill")
                        .font(.system(size: 12))
                }
            }
            .foregroundStyle(selected ? Theme.ink : Theme.silver)
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .background(
                selected
                    ? AnyShapeStyle(Theme.goldGradient)
                    : AnyShapeStyle(Color.white.opacity(0.06))
            )
            .clipShape(RoundedRectangle(cornerRadius: 12))
            .overlay(
                RoundedRectangle(cornerRadius: 12)
                    .stroke(selected ? Color.clear : Color.white.opacity(0.1), lineWidth: 1)
            )
        }
    }

    // 차량 카드
    private var vehicleCard: some View {
        VStack(alignment: .leading, spacing: 0) {
            // 사진
            Group {
                if let img = carImage {
                    Image(uiImage: img)
                        .resizable()
                        .scaledToFill()
                        .frame(maxWidth: .infinity)
                        .frame(height: 170)
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                } else {
                    RoundedRectangle(cornerRadius: 14)
                        .fill(Color.white.opacity(0.03))
                        .overlay(
                            VStack(spacing: 6) {
                                Image(systemName: "photo")
                                    .font(.system(size: 22))
                                    .foregroundStyle(Theme.gold.opacity(0.7))
                                Text("탭해서 차량 사진을 선택하세요")
                                    .font(pd(11))
                                    .foregroundStyle(Color.white.opacity(0.45))
                            }
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 14)
                                .stroke(style: StrokeStyle(lineWidth: 1.5, dash: [5, 4]))
                                .foregroundStyle(Color.white.opacity(0.18))
                        )
                        .frame(height: 170)
                }
            }
            .contentShape(RoundedRectangle(cornerRadius: 14))
            .onTapGesture { showPhotoDialog = true }
            .confirmationDialog("차량 사진", isPresented: $showPhotoDialog, titleVisibility: .visible) {
                Button("앨범에서 선택") { showPicker = true }
                Button("샘플 · 레드") { setSample("car-red") }
                Button("샘플 · 블루") { setSample("car-blue") }
                Button("샘플 · 스카이") { setSample("car-sky") }
                if carImage != nil {
                    Button("사진 제거", role: .destructive) {
                        carImage = nil
                        CarImageStore.clear(for: v.id)
                    }
                }
                Button("취소", role: .cancel) {}
            }

            // 이름 + 번호판
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(v.name)
                        .font(gm(18, .medium))
                    if let maker = v.maker {
                        Text("\(maker)\(v.year.map { " · \($0)년식" } ?? "")")
                            .font(pd(11))
                            .foregroundStyle(Theme.muted)
                    }
                }
                Spacer()
                if let plate = v.plate {
                    Text(plate)
                        .font(gm(12, .medium))
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(Color.white.opacity(0.06))
                        .overlay(Capsule().stroke(Color.white.opacity(0.1), lineWidth: 1))
                        .clipShape(Capsule())
                }
            }
            .padding(.top, 14)

            // 뱃지
            HStack(spacing: 6) {
                badge(v.ownership.label, color: Theme.gold)
                badge(L(v.fuelType), color: Theme.silver)
                if v.battery > 0 && v.fuelType == "전기차" {
                    badge(String(format: L("배터리 %d%%"), v.battery), color: Theme.green)
                }
            }
            .padding(.top, 10)
        }
        .padding(EdgeInsets(top: 16, leading: 16, bottom: 16, trailing: 16))
        .background(
            LinearGradient(colors: [Theme.heroTop, Theme.heroBottom], startPoint: .topLeading, endPoint: .bottomTrailing)
        )
        .clipShape(RoundedRectangle(cornerRadius: 20))
        .overlay(RoundedRectangle(cornerRadius: 20).stroke(Color.white.opacity(0.07), lineWidth: 1))
    }

    private func badge(_ label: String, color: Color) -> some View {
        Text(label)
            .font(pd(10.5, .semibold))
            .foregroundStyle(color)
            .padding(.horizontal, 9)
            .padding(.vertical, 4)
            .overlay(Capsule().stroke(color.opacity(0.4), lineWidth: 1))
    }

    // 상세 정보
    private var infoSection: some View {
        VStack(spacing: 0) {
            infoRow("누적 주행", "\(grouped(v.odometerKm)) km")

            if v.ownership != .purchase {
                if let limit = v.leaseLimitKm {
                    divider
                    infoRow("약정거리", "\(grouped(v.leaseDriven)) / \(grouped(limit)) km")
                }
                if let over = v.leaseOverFeeWon {
                    divider
                    infoRow("약정 초과 요금", "\(won(over)) / km")
                }
                if let fee = v.monthlyFeeWon {
                    divider
                    infoRow("월 납입금", won(fee))
                }
                if let start = v.contractStart {
                    divider
                    infoRow("계약 시작", start)
                }
                if let end = v.contractEnd {
                    divider
                    infoRow("계약 종료", end)
                }
                if let start = v.contractStart, let end = v.contractEnd {
                    divider
                    infoRow("계약 기간", contractTermLabel(start, end))
                }
            } else if let price = v.purchasePriceWon {
                divider
                infoRow("구매가", won(price))
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 4)
        .background(Theme.card)
        .clipShape(RoundedRectangle(cornerRadius: 16))
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(Theme.cardBorder, lineWidth: 1))
    }

    private var divider: some View {
        Rectangle().fill(Color.white.opacity(0.06)).frame(height: 1)
    }

    // 계약 기간 라벨 (예: "5년" 또는 "3년 6개월")
    private func contractTermLabel(_ start: String, _ end: String) -> String {
        guard let s = Vehicle.parseDay(start), let e = Vehicle.parseDay(end) else { return "-" }
        let c = Calendar.current.dateComponents([.year, .month], from: s, to: e)
        let y = c.year ?? 0, m = c.month ?? 0
        if y > 0 && m > 0 { return "\(y)년 \(m)개월" }
        if y > 0 { return "\(y)년" }
        return "\(m)개월"
    }

    private func infoRow(_ label: String, _ value: String) -> some View {
        HStack {
            Text(L(label)).font(pd(12)).foregroundStyle(Theme.muted)
            Spacer()
            Text(value).font(gm(13, .medium))
        }
        .padding(.vertical, 12)
    }

    private func setSample(_ name: String) {
        guard let img = CarImageStore.sample(name) else { return }
        carImage = img
        CarImageStore.save(img, for: v.id)
    }
}
