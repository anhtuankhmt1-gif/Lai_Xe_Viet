package vn.laixeviet.nav.engine

object VietnamSafetyCatalog {
    val nationwidePoints: List<SafetyPoint> = listOf(
        // === NAM TRUNG BỘ (Bảo An, Khánh Hòa – Cam Ranh – Nha Trang) ===
        SafetyPoint("nt_ba_1", "📷 Camera phạt nguội QL1A Bảo An", 11.6120, 108.9820, 0.0, 60, SafetyCategory.CAMERA_PHAT_NGUOI),
        SafetyPoint("nt_pr_1", "🚦 Camera vượt đèn đỏ Ngã 5 Phủ Hà", 11.5685, 108.9912, 0.0, 50, SafetyCategory.CAMERA_DEN_DO),
        SafetyPoint("nt_dl_1", "🎯 Camera tốc độ QL1A Du Long", 11.6950, 109.0210, 0.0, 80, SafetyCategory.CAMERA_TOC_DO),
        SafetyPoint("kh_cl_1", "📹 Camera giao thông Cao tốc Cam Lâm", 11.7850, 109.0620, 0.0, 90, SafetyCategory.CAMERA_GIAO_THONG),
        SafetyPoint("kh_ct_1", "🏘️ Bắt đầu khu dân cư Cam Thịnh Đông", 11.8820, 109.1240, 0.0, 60, SafetyCategory.BIEN_BAO),
        SafetyPoint("kh_ct_2", "🛣️ Hết khu dân cư Cam Thịnh Đông", 11.9080, 109.1410, 0.0, 80, SafetyCategory.BIEN_BAO),
        SafetyPoint("kh_cr_1", "🚦 Camera vượt đèn đỏ Ngã 3 Cam Ranh", 11.9980, 109.2150, 0.0, 60, SafetyCategory.CAMERA_DEN_DO),
        SafetyPoint("kh_bd_1", "🎯 Camera tốc độ Đại lộ Nguyễn Tất Thành", 12.1450, 109.1880, 0.0, 80, SafetyCategory.CAMERA_TOC_DO),
        SafetyPoint("kh_nt_1", "📷 Camera phạt nguội Mã Vòng Nha Trang", 12.2485, 109.1815, 0.0, 50, SafetyCategory.CAMERA_PHAT_NGUOI),
        SafetyPoint("kh_nt_2", "🚦 Camera vượt đèn đỏ Trần Phú – Lê Thánh Tôn", 12.2388, 109.1967, 0.0, 50, SafetyCategory.CAMERA_DEN_DO),
        SafetyPoint("kh_dc_1", "🚇 Hầm Đèo Cả (Giới hạn 60 km/h)", 12.8780, 109.3920, 0.0, 60, SafetyCategory.BIEN_BAO),

        // === MIỀN BẮC (Hà Nội – Hải Phòng – Lạng Sơn – Nội Bài Lào Cai) ===
        SafetyPoint("hn_nts", "📷 Camera phạt nguội Ngã tư Sở", 21.0033, 105.8201, 0.0, 50, SafetyCategory.CAMERA_PHAT_NGUOI),
        SafetyPoint("hn_cg", "🚦 Camera vượt đèn đỏ Cầu Giấy", 21.0365, 105.7905, 0.0, 50, SafetyCategory.CAMERA_DEN_DO),
        SafetyPoint("hn_vd3", "📹 Camera giao thông Vành đai 3", 20.9850, 105.8050, 0.0, 80, SafetyCategory.CAMERA_GIAO_THONG),
        SafetyPoint("hn_tl", "🎯 Camera tốc độ Đại lộ Thăng Long", 21.0050, 105.7200, 0.0, 100, SafetyCategory.CAMERA_TOC_DO),
        SafetyPoint("hn_hp1", "🎯 Camera tốc độ Cao tốc Hà Nội – Hải Phòng", 20.9200, 106.2500, 0.0, 120, SafetyCategory.CAMERA_TOC_DO),
        SafetyPoint("hn_pv1", "📷 Camera phạt nguội Cao tốc Pháp Vân – Cầu Giẽ", 20.8950, 105.8620, 0.0, 100, SafetyCategory.CAMERA_PHAT_NGUOI),
        SafetyPoint("nb_lc1", "📹 Camera giao thông Cao tốc Nội Bài – Lào Cai", 21.3100, 105.5800, 0.0, 100, SafetyCategory.CAMERA_GIAO_THONG),
        SafetyPoint("ls_cl1", "⚠️ Bắt đầu cấm vượt Đèo Chi Lăng (QL1A)", 21.6580, 106.5920, 0.0, 50, SafetyCategory.BIEN_BAO),

        // === MIỀN TRUNG (Nghệ An – Huế – Đà Nẵng) ===
        SafetyPoint("na_ql1", "📷 Camera phạt nguội QL1A TP. Vinh", 18.6796, 105.6813, 0.0, 60, SafetyCategory.CAMERA_PHAT_NGUOI),
        SafetyPoint("hue_ql1", "🚦 Camera vượt đèn đỏ Hùng Vương – Huế", 16.4637, 107.5909, 0.0, 50, SafetyCategory.CAMERA_DEN_DO),
        SafetyPoint("dn_hv", "🚇 Hầm Hải Vân (Giới hạn 60 km/h)", 16.1850, 108.1300, 0.0, 60, SafetyCategory.BIEN_BAO),
        SafetyPoint("dn_nbh", "📷 Camera phạt nguội Ngã ba Huế – Đà Nẵng", 16.0650, 108.1810, 0.0, 50, SafetyCategory.CAMERA_PHAT_NGUOI),
        SafetyPoint("dn_cr", "📹 Camera giao thông Cầu Rồng – Nguyễn Văn Linh", 16.0611, 108.2275, 0.0, 50, SafetyCategory.CAMERA_GIAO_THONG),
        SafetyPoint("dn_cm8", "🎯 Camera tốc độ Cách Mạng Tháng 8", 16.0280, 108.2080, 0.0, 60, SafetyCategory.CAMERA_TOC_DO),

        // === MIỀN NAM & TÂY NGUYÊN (TP.HCM – Đồng Nai – Cần Thơ – Đà Lạt) ===
        SafetyPoint("hcm_as", "📷 Camera phạt nguội Nút giao An Sương", 10.8442, 106.6140, 0.0, 50, SafetyCategory.CAMERA_PHAT_NGUOI),
        SafetyPoint("hcm_dbp", "🚦 Camera vượt đèn đỏ Điện Biên Phủ – Hàng Xanh", 10.8015, 106.7115, 0.0, 50, SafetyCategory.CAMERA_DEN_DO),
        SafetyPoint("hcm_xlhn", "📹 Camera giao thông Xa lộ Hà Nội", 10.8250, 106.7620, 0.0, 60, SafetyCategory.CAMERA_GIAO_THONG),
        SafetyPoint("hcm_nvl", "🎯 Camera tốc độ Nguyễn Văn Linh", 10.7285, 106.6950, 0.0, 70, SafetyCategory.CAMERA_TOC_DO),
        SafetyPoint("hcm_lt1", "🚧 Trạm thu phí BOT Long Phước", 10.7932, 106.8420, 0.0, 60, SafetyCategory.BIEN_BAO),
        SafetyPoint("hcm_lt2", "🎯 Camera tốc độ Cao tốc TP.HCM – Long Thành", 10.7850, 106.9050, 0.0, 120, SafetyCategory.CAMERA_TOC_DO),
        SafetyPoint("hcm_tl", "📹 Camera giao thông Cao tốc TP.HCM – Trung Lương", 10.6350, 106.4520, 0.0, 100, SafetyCategory.CAMERA_GIAO_THONG),
        SafetyPoint("ct_cau", "📷 Camera phạt nguội Cầu Cần Thơ", 10.0365, 105.8120, 0.0, 60, SafetyCategory.CAMERA_PHAT_NGUOI),
        SafetyPoint("dl_pr", "⚠️ Bắt đầu cấm vượt Đèo Prenn – Đà Lạt", 11.8980, 108.4450, 0.0, 50, SafetyCategory.BIEN_BAO),
        SafetyPoint("bb_pr_ba", "🏘️ Bắt đầu khu dân cư P. Bảo An (50 km/h)", 11.5960, 108.9740, 0.0, 50, SafetyCategory.BIEN_BAO),
        SafetyPoint("bb_ql1_pr", "🛑 Biển tốc độ 60 km/h QL1A Phan Rang", 11.5750, 108.9850, 0.0, 60, SafetyCategory.BIEN_BAO),
        SafetyPoint("bb_cl_vh", "🛑 Biển tốc độ 90 km/h Cao tốc Cam Lâm", 11.8250, 109.0850, 0.0, 90, SafetyCategory.BIEN_BAO),
        SafetyPoint("bb_nt_kdc", "🏘️ Bắt đầu khu dân cư cửa ngõ Nha Trang (50 km/h)", 12.2220, 109.1650, 0.0, 50, SafetyCategory.BIEN_BAO),
        SafetyPoint("bb_hn_kdc", "🏘️ Bắt đầu khu dân cư Giải Phóng – Hà Nội (50 km/h)", 20.9750, 105.8410, 0.0, 50, SafetyCategory.BIEN_BAO),
        SafetyPoint("bb_hcm_kdc", "🏘️ Bắt đầu khu dân cư Mai Chí Thọ – TP.HCM (60 km/h)", 10.7820, 106.7420, 0.0, 60, SafetyCategory.BIEN_BAO),
        SafetyPoint("bb_dn_cv", "⚠️ Bắt đầu cấm vượt Cầu Thuận Phước – Đà Nẵng", 16.0950, 108.2210, 0.0, 50, SafetyCategory.BIEN_BAO),
        SafetyPoint("bb_cl_dist", "📏 Đoạn đường đo khoảng cách 35m–100m (Cao tốc Cam Lâm)", 11.8050, 109.0710, 0.0, 90, SafetyCategory.BIEN_BAO),
        SafetyPoint("bb_pr_out", "🛣️ Hết khu dân cư P. Bảo An (QL1A)", 11.6220, 108.9880, 0.0, 80, SafetyCategory.BIEN_BAO),
        SafetyPoint("bb_lt_dist", "📏 Đoạn đường đo khoảng cách an toàn (Long Thành – Dầu Giây)", 10.7890, 106.8720, 0.0, 120, SafetyCategory.BIEN_BAO),
        SafetyPoint("bb_pv_dist", "📏 Đoạn đường đo khoảng cách an toàn (Pháp Vân – Cầu Giẽ)", 20.9080, 105.8590, 0.0, 100, SafetyCategory.BIEN_BAO),
        SafetyPoint("bb_dl_cv", "⚠️ Bắt đầu cấm vượt Đèo Du Long (QL1A)", 11.7120, 109.0290, 0.0, 60, SafetyCategory.BIEN_BAO)
    )
}
