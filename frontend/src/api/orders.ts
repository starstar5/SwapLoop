import { apiClient } from './client';
import type { ApiEnvelope, OrderDto, PageDto } from './types';

export async function list(status?: OrderDto['status']) {
  const params = status ? { status, page: 1, size: 100 } : { page: 1, size: 100 };
  return (await apiClient.get<ApiEnvelope<PageDto<OrderDto>>>('/orders', { params })).data.data;
}

export async function detail(id: string) {
  return (await apiClient.get<ApiEnvelope<OrderDto>>(`/orders/${id}`)).data.data;
}

export async function receive(id: string) {
  return (await apiClient.post<ApiEnvelope<OrderDto>>(`/orders/${id}/receive`)).data.data;
}
