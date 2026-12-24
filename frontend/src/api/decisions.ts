import { apiClient } from './client';
import type { AgentLogDto, ApiEnvelope, PageDto } from './types';

export interface DecisionQuery {
  itemId?: string;
  planId?: string;
  ruleCode?: string;
  page?: number;
  size?: number;
}

export async function list(query: DecisionQuery = {}) {
  return (await apiClient.get<ApiEnvelope<PageDto<AgentLogDto>>>('/agent/logs', {
    params: { page: 1, size: 20, ...query },
  })).data.data;
}
