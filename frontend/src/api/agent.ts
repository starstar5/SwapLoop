import { apiClient } from './client';
import type { AdviceDto, AgentStatsDto, ApiEnvelope } from './types';

export async function recommendations(itemId: string) {
  return (await apiClient.get<ApiEnvelope<AdviceDto>>('/agent/recommendations', { params: { itemId } })).data.data;
}

export async function stats() {
  return (await apiClient.get<ApiEnvelope<AgentStatsDto>>('/agent/stats')).data.data;
}
