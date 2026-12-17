export const MAP_VI = {
  title: 'Bản đồ đội xe',
  listTitle: 'Vị trí mới nhất',
  searchPlaceholder: 'Tìm theo biển số hoặc mã chuyến...',
  allSources: 'Mọi nguồn vị trí',
  allTripStates: 'Mọi trạng thái chuyến',
  withTrip: 'Đang có chuyến',
  withoutTrip: 'Không có chuyến',
  liveBadge: 'Cập nhật trực tiếp',
  refresh: 'Tải lại',
  focusOnMap: 'Xem trên bản đồ',
  noBasemapNotice:
    'Chưa cấu hình nền bản đồ PMTiles (VITE_PMTILES_URL): đang hiển thị lưới toạ độ nội bộ theo ADR-09.',
  plate: 'Xe',
  source: 'Nguồn',
  recordedAt: 'Thời điểm',
  trip: 'Chuyến',
  tripStatus: 'Trạng thái',
  nextStop: 'Điểm kế tiếp',
  actions: 'Thao tác',
  noTrip: 'Không có chuyến',
  empty:
    'Chưa có vị trí nào. Xe cần có thiết bị giám sát hoặc tài xế đang trong ca đã đồng ý chia sẻ vị trí.',
  osmAttribution: '© OpenStreetMap contributors',
  sources: {
    DEVICE: 'Thiết bị giám sát',
    PHONE: 'Điện thoại tài xế',
  },
} as const;
