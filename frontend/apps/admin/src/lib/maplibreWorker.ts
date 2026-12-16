// maplibre-gl 6 dùng qua bundler phải được chỉ đường dẫn worker, nếu không bản đồ trắng ("Worker failed to load")
import { setWorkerUrl } from 'maplibre-gl';
import workerUrl from 'maplibre-gl/dist/maplibre-gl-worker.mjs?worker&url';

setWorkerUrl(workerUrl);
