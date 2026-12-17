export const HOME_VI = {
  workItems: 'Việc cần xử lý',
  waitingOrders: 'Đơn chờ xếp chuyến',
  tripsToday: 'Chuyến hôm nay',
  runningTrips: 'Chuyến đang chạy',
  expiring: 'Giấy tờ sắp hết hạn',
  onTime: 'Đúng khung giờ (từ đầu tháng)',
  completedTrips: 'Chuyến hoàn thành (từ đầu tháng)',
  loadFailed: 'Chưa tải được. Mở lại trang để thử lại.',
  noWorkItems: 'Không có việc cần xử lý',
  openDispatch: 'Mở bảng điều phối',
  showingTopWorkItems: (shown: number, total: number) =>
    `Đang hiển thị ${String(shown)} / ${String(total)} việc cần xử lý mới nhất`,
  viewAllWorkItems: (total: number) => `Xem toàn bộ (${String(total)})`,
} as const;
