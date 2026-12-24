import { apiClient } from './client';
import type { ApiEnvelope, HandoverDto, InboxDto, NotificationDto, ProfileDto } from './types';

export async function profile() {
  return (await apiClient.get<ApiEnvelope<ProfileDto>>('/profile')).data.data;
}

export async function updateProfile(nickname: string, bio: string) {
  return (await apiClient.patch<ApiEnvelope<ProfileDto>>('/profile', { nickname, bio })).data.data;
}

export async function inbox(page = 1, size = 20) {
  return (await apiClient.get<ApiEnvelope<InboxDto>>('/notifications', { params: { page, size } })).data.data;
}

export async function markRead(id: string) {
  return (await apiClient.post<ApiEnvelope<null>>(`/notifications/${id}/read`)).data.data;
}

export async function handover(orderId: string) {
  return (await apiClient.get<ApiEnvelope<HandoverDto>>(`/orders/${orderId}/handover`)).data.data;
}

export async function proposeHandover(orderId: string, version: number, meetingAt: string, place: string) {
  return (await apiClient.put<ApiEnvelope<HandoverDto>>(`/orders/${orderId}/handover`, { version, meetingAt, place })).data.data;
}

export async function acceptHandover(orderId: string, version: number) {
  return (await apiClient.post<ApiEnvelope<HandoverDto>>(`/orders/${orderId}/handover/accept`, { version })).data.data;
}

export type { NotificationDto };
