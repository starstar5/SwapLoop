import { apiClient } from './client';
import type { ApiEnvelope, ItemDto, PageDto } from './types';

export async function listCategories() {
  return (await apiClient.get<ApiEnvelope<import('./types').CategoryDto[]>>('/categories')).data.data;
}

export interface ItemQuery {
  scope?: 'hall' | 'mine';
  keyword?: string;
  categoryId?: string;
  categoryScope?: 'item' | 'wish';
  status?: 'AVAILABLE' | 'OFF_SHELF' | 'LOCKED' | 'EXCHANGED';
  page?: number;
  size?: number;
}

export interface PublishItem {
  title: string;
  description?: string;
  categoryId: string;
  valueCents: number;
  wishCategoryIds: string[];
}

export async function list(query: ItemQuery = {}) {
  return (await apiClient.get<ApiEnvelope<PageDto<ItemDto>>>('/items', { params: query })).data.data;
}

export async function detail(id: string) {
  return (await apiClient.get<ApiEnvelope<ItemDto>>(`/items/${id}`)).data.data;
}

export async function publish(item: PublishItem) {
  return (await apiClient.post<ApiEnvelope<ItemDto>>('/items', item)).data.data;
}

export async function update(id: string, rowVersion: number, draft: Partial<PublishItem>) {
  return (await apiClient.patch<ApiEnvelope<ItemDto>>(`/items/${id}`, { rowVersion, ...draft })).data.data;
}

export async function setListingStatus(id: string, rowVersion: number, status: 'AVAILABLE' | 'OFF_SHELF') {
  return (await apiClient.patch<ApiEnvelope<ItemDto>>(`/items/${id}`, { rowVersion, status })).data.data;
}

export async function uploadImage(id: string, rowVersion: number, file: File) {
  const form = new FormData();
  form.append('file', file);
  form.append('rowVersion', String(rowVersion));
  return (await apiClient.post<ApiEnvelope<ItemDto>>(`/items/${id}/images`, form)).data.data;
}

export async function readImage(id: string, imageId: string) {
  return (await apiClient.get<Blob>(`/items/${id}/images/${imageId}`, { responseType: 'blob' })).data;
}

export async function arrangeImages(id: string, rowVersion: number, imageIds: string[]) {
  return (await apiClient.put<ApiEnvelope<ItemDto>>(`/items/${id}/images`, { rowVersion, imageIds })).data.data;
}

export async function deleteImage(id: string, imageId: string, rowVersion: number) {
  return (await apiClient.delete<ApiEnvelope<ItemDto>>(`/items/${id}/images/${imageId}`, { params: { rowVersion } })).data.data;
}
