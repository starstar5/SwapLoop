import { apiClient } from './client';
import type { ApiEnvelope, MatchDto, PageDto } from './types';

export async function list(page = 1, size = 20, status?: MatchDto['status']) {
  const params = { page, size, status };
  return (await apiClient.get<ApiEnvelope<PageDto<MatchDto>>>('/matches', { params })).data.data;
}

export async function detail(id: string) {
  return (await apiClient.get<ApiEnvelope<MatchDto>>(`/matches/${id}`)).data.data;
}

export async function accept(id: string) {
  return (await apiClient.post<ApiEnvelope<MatchDto>>(`/matches/${id}/accept`)).data.data;
}

export async function reject(id: string) {
  return (await apiClient.post<ApiEnvelope<MatchDto>>(`/matches/${id}/reject`)).data.data;
}
