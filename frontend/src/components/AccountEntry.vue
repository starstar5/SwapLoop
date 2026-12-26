<script setup lang="ts">
import { ref } from 'vue';
import { User, Lock, ArrowRight } from '@element-plus/icons-vue';
import { register } from '@/api/auth';
import { useAuthStore } from '@/stores/auth';

defineProps<{ notice: string }>();
const auth = useAuthStore();
const creating = ref(false);
const username = ref('');
const password = ref('');
const nickname = ref('');
const error = ref('');
const busy = ref(false);

function toggleForm() {
  creating.value = !creating.value;
  password.value = '';
  error.value = '';
}

async function submit() {
  if (busy.value) return;
  error.value = '';
  const name = username.value.trim().toLowerCase();
  if (creating.value) {
    if (!/^[a-z0-9_]{4,32}$/.test(name)) {
      error.value = '账号需为 4 至 32 位字母、数字或下划线。';
      return;
    }
    if (!nickname.value.trim()) {
      error.value = '请填写昵称。';
      return;
    }
    if ([...password.value].length < 8 || new TextEncoder().encode(password.value).length > 72) {
      error.value = '密码至少 8 个字符，最多 72 个 UTF-8 字节。';
      return;
    }
  }
  busy.value = true;
  let registered = false;
  try {
    if (creating.value) {
      await register({ username: name, nickname: nickname.value.trim(), password: password.value });
      registered = true;
    }
    await auth.login(name, password.value);
  } catch (reason: any) {
    if (registered) {
      toggleForm();
      error.value = '账号已创建，请重新输入密码登录。';
    } else {
      error.value = reason.response?.data?.message || '暂时无法连接校园交换服务，请稍后重试。';
    }
  } finally {
    busy.value = false;
  }
}
</script>

<template>
  <main class="entry">
    <div class="entry-scene">
      <div class="entry-brand brand-name">易物圈</div>
      <div class="entry-caption">
        <h1>让闲置在校园里流转</h1>
        <p>发布你的闲置，换回心仪的好物。</p>
      </div>
      <img src="/images/exchange-campus.svg" alt="" />
    </div>
    <section class="entry-panel">
      <form @submit.prevent="submit">
        <h2>{{ creating ? '创建账号' : '欢迎回来' }}</h2>
        <p>{{ creating ? '设置账号和昵称，加入校园交换。' : '登录易物圈，查看你的校园交换进度。' }}</p>
        <label
          >账号
          <el-input
            v-model="username"
            required
            maxlength="32"
            autocomplete="username"
            :prefix-icon="User"
            :placeholder="creating ? '4 至 32 位字母、数字或下划线' : '请输入账号'"
          />
        </label>
        <label v-if="creating"
          >昵称
          <el-input
            v-model="nickname"
            required
            maxlength="32"
            :prefix-icon="User"
            autocomplete="nickname"
            placeholder="同学们如何称呼你"
          />
        </label>
        <label
          >密码
          <el-input
            v-model="password"
            type="password"
            show-password
            required
            :prefix-icon="Lock"
            :autocomplete="creating ? 'new-password' : 'current-password'"
            :placeholder="creating ? '至少 8 个字符' : '请输入密码'"
          />
        </label>
        <p v-if="error || notice" class="entry-error" role="alert">{{ error || notice }}</p>
        <el-button type="primary" native-type="submit" :loading="busy" :disabled="busy">
          {{ creating ? '注册并登录' : '登录' }} <el-icon><ArrowRight /></el-icon>
        </el-button>
        <div class="entry-switch">
          {{ creating ? '已有账号？' : '还没有账号？' }}
          <button type="button" :disabled="busy" @click="toggleForm">
            {{ creating ? '返回登录' : '注册账号' }}
          </button>
        </div>
      </form>
    </section>
  </main>
</template>

<style scoped lang="scss">
.entry {
  display: grid;
  grid-template-columns: 51% 1fr;
  min-height: 100dvh;
  padding: clamp(16px, 2vw, 36px);
  background: white;
  color: var(--ink);
}
.entry-scene {
  display: flex;
  flex-direction: column;
  background: #edf3f7;
  border-radius: 8px;
  overflow: hidden;
}
.entry-brand {
  margin: clamp(26px, 3vw, 60px);
}
.entry-caption {
  text-align: center;
  margin: auto 0;
  padding: 20px 0 10px;
}
.entry-caption h1 {
  font-size: clamp(28px, 3vw, 54px);
  font-weight: 700;
  letter-spacing: 0.025em;
  margin: 0;
}
.entry-caption p {
  margin: 16px 0 0;
  color: var(--primary);
  letter-spacing: 0.04em;
  font-size: clamp(15px, 1.25vw, 21px);
}
.entry-scene img {
  display: block;
  width: 100%;
  margin-top: auto;
}
.entry-panel {
  display: grid;
  place-items: center;
  padding: 40px 6vw;
}
form {
  width: min(100%, 388px);
}
h2 {
  margin: 0;
  font-size: 32px;
  letter-spacing: 0.02em;
  color: var(--ink);
}
form p {
  font-size: 14px;
  margin: 10px 0 34px;
  color: var(--muted);
  line-height: 1.65;
}
label {
  display: grid;
  gap: 9px;
  margin: 20px 0;
  font-size: 15px;
  font-weight: 550;
}
:deep(.el-input__wrapper) {
  min-height: 50px;
  padding-inline: 15px;
  border-radius: 5px;
  background: #fff;
}
:deep(.el-input__inner) {
  font-size: 15px;
}
.entry-panel .el-button {
  width: 100%;
  height: 50px;
  margin-top: 8px;
  border-radius: 5px;
  background: var(--primary);
  border-color: var(--primary);
  font-size: 16px;
  font-weight: 600;
  letter-spacing: 0.06em;
}
.entry-panel .el-button:hover {
  background: var(--ink);
}
.el-button .el-icon {
  margin-left: 8px;
}
.entry-error {
  color: #ac4539;
  margin: 4px 0 12px;
}
.entry-switch {
  text-align: center;
  font-size: 14px;
  margin-top: 23px;
  color: var(--muted);
}
.entry-switch button {
  color: var(--primary);
  border: none;
  background: none;
  padding: 6px;
  font-weight: 700;
  font-size: inherit;
}
.entry-switch button:hover {
  text-decoration: underline;
}
@media (max-width: 760px) {
  .entry {
    grid-template-columns: 1fr;
    grid-template-rows: auto 1fr;
    padding: 12px;
  }
  .entry-scene {
    position: relative;
    border-radius: 6px;
    min-height: clamp(112px, 21dvh, 180px);
    justify-content: center;
  }
  .entry-brand {
    font-size: 20px;
    margin: 20px;
  }
  .entry-caption {
    display: none;
  }
  .entry-scene img {
    position: absolute;
    right: 0;
    bottom: 0;
    width: min(56%, 300px);
    mask-image: linear-gradient(to right, transparent, black 24%);
  }
  .entry-panel {
    align-items: start;
    padding: 36px 16px;
  }
  h2 { font-size: 26px; }
}
</style>
