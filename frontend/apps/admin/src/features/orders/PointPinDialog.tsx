import { useQuery } from '@tanstack/react-query';
import { unwrapResponse } from '@tms/api-client';
import { Alert, AutoComplete, Button, Col, Form, InputNumber, Modal, Row, Spin } from 'antd';
import { Component, lazy, type ReactNode, Suspense, useEffect, useState } from 'react';
import { api } from '../../lib/api';
import { ORDERS_VI } from './vi';

const LocationMapPicker = lazy(() => import('../masterdata/LocationMapPicker'));

export interface PinPosition {
  readonly lat: number;
  readonly lng: number;
}

/** Chỗ mở bản đồ khi điểm chưa có ghim (TP.HCM, như trang Địa điểm). */
const DEFAULT_CENTER: PinPosition = { lat: 10.8231, lng: 106.6297 };
const MIN_QUERY = 3;

/** Bản đồ không tải được hoặc máy không có WebGL: chỉ mất bản đồ, biểu mẫu đơn vẫn còn. */
class MapBoundary extends Component<{ readonly children: ReactNode }, { failed: boolean }> {
  override state = { failed: false };

  static getDerivedStateFromError() {
    return { failed: true };
  }

  override render() {
    return this.state.failed ? (
      <Alert type="warning" showIcon title={ORDERS_VI.pin.mapFailed} />
    ) : (
      this.props.children
    );
  }
}

interface PointPinDialogProps {
  readonly address: string;
  readonly position: PinPosition | null;
  readonly onSave: (position: PinPosition | null) => void;
  readonly onCancel: () => void;
}

/** Tìm địa chỉ rồi chỉnh ghim. Chỉ lưu vị trí mà điều phối đã chọn, không lưu vị trí mặc định của bản đồ. */
export function PointPinDialog({ address, position, onSave, onCancel }: PointPinDialogProps) {
  const [lat, setLat] = useState(position?.lat ?? null);
  const [lng, setLng] = useState(position?.lng ?? null);
  const [text, setText] = useState(address);
  const [query, setQuery] = useState(position ? '' : address.trim());

  useEffect(() => {
    // Đổi chữ mới tìm lại; ngừng gõ 400 ms (tab 6)
    if (text === address) {
      return;
    }
    const timer = window.setTimeout(() => {
      setQuery(text.trim());
    }, 400);
    return () => {
      window.clearTimeout(timer);
    };
  }, [text, address]);

  const search = useQuery({
    queryKey: ['geocode', query],
    enabled: query.length >= MIN_QUERY,
    retry: false,
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/geocode', { params: { query: { q: query } } })),
  });
  const candidates = search.data ?? [];

  const pick = (nextLat: number, nextLng: number) => {
    setLat(nextLat);
    setLng(nextLng);
  };
  const chosen = lat !== null && lng !== null ? { lat, lng } : null;
  const shown = chosen ?? DEFAULT_CENTER;

  return (
    <Modal
      open
      width={720}
      title={ORDERS_VI.pin.title}
      onCancel={onCancel}
      footer={[
        ...(position
          ? [
              <Button
                key="clear"
                danger
                onClick={() => {
                  onSave(null);
                }}
              >
                {ORDERS_VI.pin.clear}
              </Button>,
            ]
          : []),
        <Button key="cancel" onClick={onCancel}>
          {ORDERS_VI.pin.cancel}
        </Button>,
        <Button
          key="save"
          type="primary"
          disabled={!chosen}
          onClick={() => {
            onSave(chosen);
          }}
        >
          {ORDERS_VI.pin.save}
        </Button>,
      ]}
    >
      <Form layout="vertical" component="div">
        <Form.Item
          label={ORDERS_VI.pin.search}
          htmlFor="pin-search"
          help={
            search.isError
              ? ORDERS_VI.pin.searchFailed
              : search.isSuccess && candidates.length === 0
                ? ORDERS_VI.pin.noResult
                : undefined
          }
        >
          <AutoComplete
            id="pin-search"
            value={text}
            options={candidates.map((c, index) => ({
              value: String(index),
              label: [c.name, c.addressText].filter(Boolean).join(' — '),
            }))}
            showSearch={{ onSearch: setText }}
            onSelect={(value) => {
              const found = candidates[Number(value)];
              if (found?.lat !== undefined && found.lng !== undefined) {
                pick(found.lat, found.lng);
              }
            }}
          />
        </Form.Item>
        <MapBoundary>
          <Suspense fallback={<Spin />}>
            <LocationMapPicker lat={shown.lat} lng={shown.lng} onPick={pick} />
          </Suspense>
        </MapBoundary>
        {chosen ? null : (
          <Alert
            type="info"
            showIcon
            title={ORDERS_VI.pin.notChosen}
            style={{ marginTop: 8, marginBottom: 8 }}
          />
        )}
        <Row gutter={12} style={{ marginTop: 12 }}>
          <Col span={12}>
            <Form.Item label={ORDERS_VI.pin.lat} htmlFor="pin-lat">
              <InputNumber<number>
                id="pin-lat"
                min={-90}
                max={90}
                step={0.0001}
                style={{ width: '100%' }}
                value={lat}
                onChange={setLat}
              />
            </Form.Item>
          </Col>
          <Col span={12}>
            <Form.Item label={ORDERS_VI.pin.lng} htmlFor="pin-lng">
              <InputNumber<number>
                id="pin-lng"
                min={-180}
                max={180}
                step={0.0001}
                style={{ width: '100%' }}
                value={lng}
                onChange={setLng}
              />
            </Form.Item>
          </Col>
        </Row>
      </Form>
    </Modal>
  );
}
