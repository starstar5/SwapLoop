export interface ApiEnvelope<T> {
  code: string;
  message: string;
  data: T;
}

export interface UserDto {
  id: string;
  username: string;
  nickname: string;
}

export interface ProfileDto extends UserDto { bio: string }
export interface NotificationDto { id: string; logId: string | null; message: string; readAt: string | null; createdAt: string }
export interface InboxDto extends PageDto<NotificationDto> { unreadCount: number }
export interface HandoverDto { version: number; meetingAt: string | null; place: string | null; acceptedCount: number; memberCount: number; myAccepted: boolean }
export interface AdviceDto {
  itemId: string;
  reasonCode: 'NO_CATEGORY' | 'PRICE_GAP' | 'NO_CYCLE' | 'READY';
  reason: string;
  filters: { sameOwner: number; wrongCategory: number; overBudget: number; eligible: number };
  suggestions: Array<{ type: 'ADD_CATEGORY' | 'ADJUST_VALUE'; candidateItemId: string; categoryId: string; memberCount: 2 | 3; suggestedValueCents: number; changeCents: number; maxGapPct: number; message: string }>;
}
export interface AgentStatsDto {
  asOf: string; decisionCount: number; timedSearchCount: number; averageSearchMs: number | null;
  totalItems: number; matchedItems: number; coveragePct: number | null; pairPlans: number; triplePlans: number;
  rejectedPlans: number; rematchedPlans: number; rematchPct: number | null; orderCount: number;
  completedOrders: number; orderCompletionPct: number | null; waitReasons: Array<{ code: string; count: number }>;
  daily: Array<{ date: string; decisions: number; pairPlans: number; triplePlans: number; completedOrders: number }>;
}

export interface LoginDto {
  token: string;
  expiresIn: number;
  user: UserDto;
}

export interface PageDto<T> {
  records: T[];
  total: number;
  page: number;
  size: number;
}

export interface CategoryDto {
  parentId: string | null;
  id: string;
  name: string;
}

export interface ItemDto {
  id: string;
  ownerId: string;
  ownerNickname: string;
  title: string;
  description: string;
  categoryId: string;
  valueCents: number;
  wishCategoryIds: string[];
  imageUrls: string[];
  status: 'AVAILABLE' | 'OFF_SHELF' | 'LOCKED' | 'EXCHANGED';
  rowVersion: number;
  listedAt: string;
}

export interface TransferDto {
  itemId: string;
  itemName: string;
  valueCents: number;
  fromUserId: string;
  fromUser: string;
  toUserId: string;
  toUser: string;
}

export interface MatchDto {
  id: string;
  status: 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'EXPIRED';
  acceptedCount: number;
  memberCount: number;
  myDecision: 'WAITING' | 'ACCEPTED' | 'REJECTED';
  orderId: string | null;
  createdAt: string;
  expiresAt: string;
  transfers: TransferDto[];
}

export interface OrderDto {
  id: string;
  planId: string;
  status: 'PENDING_HANDOVER' | 'COMPLETED';
  memberCount: number;
  receivedCount: number;
  myReceived: boolean;
  createdAt: string;
  completedAt: string | null;
}

export interface AgentLogDto {
  id: string;
  itemId: string | null;
  planId: string | null;
  eventType: string;
  ruleCode: string;
  action: string;
  reason: string;
  durationMs: number;
  createdAt: string;
  decision: null | { focusItemId: string; poolSize: number; sameOwner: number; wrongCategory: number; overBudget: number; eligible: number; pairCount: number; tripleCount: number | null; excludedCycles: number; maxGapPct: number | null; reasonCode: string; searchMicros: number };
}
