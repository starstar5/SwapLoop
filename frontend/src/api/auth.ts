import { apiClient } from './client';
import type { ApiEnvelope, LoginDto, UserDto } from './types';

export interface Credentials { username: string; password: string }
export interface Registration extends Credentials { nickname: string }

export async function login(credentials: Credentials) {
  const response = await apiClient.post<ApiEnvelope<LoginDto>>('/auth/login', credentials);
  return response.data.data;
}

export async function register(account: Registration) {
  const response = await apiClient.post<ApiEnvelope<UserDto>>('/auth/register', account);
  return response.data.data;
}

export async function currentUser() {
  const response = await apiClient.get<ApiEnvelope<UserDto>>('/auth/me');
  return response.data.data;
}
