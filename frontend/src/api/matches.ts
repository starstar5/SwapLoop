import { apiClient } from './client';
import type { ApiEnvelope, MatchDto, PageDto } from './types';

export async function list(status?: MatchDto['status']) {
  return (await apiClient.get<ApiEnvelope<PageDto<MatchDto>>>('/matches', { params: status ? { status, page: 1, size: 100 } : { page: 1, size: 100 } })).data.data;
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
