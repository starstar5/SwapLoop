import axios from 'axios';

export const tokenKey = 'yiwuquan.apiToken';
export const expiryKey = 'yiwuquan.apiTokenExpiresAt';
export const apiClient = axios.create({
  baseURL: '/api',
  timeout: 10_000,
  headers: { Accept: 'application/json' },
});

// Keep each request tied to the session that created it, including image uploads.
let session = new AbortController();
export function cancelSessionRequests() {
  session.abort();
  session = new AbortController();
}

apiClient.interceptors.request.use(
  (config) => {
    config.signal = session.signal;
    const token = localStorage.getItem(tokenKey);
    if (token && !['/auth/login', '/auth/register'].includes(config.url || '')) {
      config.headers.Authorization = 'Bearer ' + token;
    }
    return config;
  },
  undefined,
  { synchronous: true },
);

apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const authorization = error.config?.headers?.Authorization;
    if (
      error.response?.status === 401 &&
      authorization &&
      authorization === 'Bearer ' + localStorage.getItem(tokenKey)
    ) {
      window.dispatchEvent(new Event('session-expired'));
    }
    return Promise.reject(error);
  },
);
