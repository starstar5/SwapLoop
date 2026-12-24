import { defineStore } from 'pinia';
import { cancelSessionRequests, expiryKey, tokenKey } from '@/api/client';
import * as authApi from '@/api/auth';
import type { UserDto } from '@/api/types';

export const useAuthStore = defineStore('auth', {
  state: () => ({
    account: null as UserDto | null,
    serverExpiry: Number(localStorage.getItem(expiryKey) || 0),
  }),
  getters: {
    signedIn: (state) => !!state.account,
  },
  actions: {
    async login(username: string, password: string) {
      const result = await authApi.login({ username: username.trim().toLowerCase(), password });
      this.serverExpiry = Date.now() + result.expiresIn * 1000;
      localStorage.setItem(expiryKey, String(this.serverExpiry));
      localStorage.setItem(tokenKey, result.token);
      this.account = result.user;
    },
    async restore() {
      if (!localStorage.getItem(tokenKey)) return;
      if (!Number.isFinite(this.serverExpiry) || Date.now() >= this.serverExpiry) {
        window.dispatchEvent(new Event('session-expired'));
        return;
      }
      this.account = await authApi.currentUser();
    },
    logout() {
      cancelSessionRequests();
      this.account = null;
      this.serverExpiry = 0;
      localStorage.removeItem(tokenKey);
      localStorage.removeItem(expiryKey);
      localStorage.removeItem('yiwuquan.user.v1');
      localStorage.removeItem('yiwuquan.sessionMode');
    },
  },
});
