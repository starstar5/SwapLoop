import { apiClient } from './client';
import type { ApiEnvelope, OrderDto, PageDto } from './types';

export async function list(page = 1, size = 20, status?: OrderDto['status']) {
  const params = { page, size, status };
  return (await apiClient.get<ApiEnvelope<PageDto<OrderDto>>>('/orders', { params })).data.data;
}

export async function detail(id: string) {
  return (await apiClient.get<ApiEnvelope<OrderDto>>(`/orders/${id}`)).data.data;
}

export async function receive(id: string) {
  return (await apiClient.post<ApiEnvelope<OrderDto>>(`/orders/${id}/receive`)).data.data;
}
