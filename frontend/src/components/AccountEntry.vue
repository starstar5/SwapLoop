<script setup lang="ts">
import { ref } from 'vue';
import { Refresh, User, Lock, ArrowRight } from '@element-plus/icons-vue';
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
      <div class="entry-brand">
        <span class="brand-mark"
          ><el-icon><Refresh /></el-icon></span
        >易物圈
      </div>
      <div class="entry-caption">
        <h1>闲物有归处，<br />交换有回响。</h1>
        <p>和同学交换闲置，找到你需要的好物。</p>
      </div>
    </div>
    <section class="entry-panel">
      <form @submit.prevent="submit">
        <h2>{{ creating ? '创建账号' : '登录易物圈' }}</h2>
        <p>{{ creating ? '设置账号和昵称，加入校园交换。' : '登录后，查看校园好物和你的交换进度。' }}</p>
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
  grid-template-columns: 52% 1fr;
  min-height: 100dvh;
  background: #fff;
}
.entry-scene {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: clamp(36px, 5vw, 88px);
  background:
    linear-gradient(180deg, #142e2580, transparent 38%, #10291dd9),
    url('/images/campus.jpg') 47% center/cover;
  color: white;
}
.entry-brand {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 24px;
  font-weight: 700;
}
.entry-brand .brand-mark {
  background: #f6fbeb;
  color: #345b43;
}
.entry-caption h1 {
  margin: 0;
  font-size: clamp(40px, 4.6vw, 76px);
  line-height: 1.24;
  letter-spacing: -0.04em;
}
.entry-caption p {
  font-size: 16px;
  margin: 22px 0 0;
  line-height: 1.7;
}
.entry-panel {
  display: grid;
  place-items: center;
  padding: 42px clamp(26px, 5vw, 84px);
}
form {
  width: min(100%, 380px);
}
h2 {
  margin: 0;
  font-size: 30px;
  color: #213f30;
}
form p {
  font-size: 14px;
  margin: 10px 0 34px;
  color: #69746c;
  line-height: 1.65;
}
label {
  display: grid;
  gap: 9px;
  margin: 20px 0;
  font-size: 14px;
  font-weight: 600;
}
:deep(.el-input__wrapper) {
  min-height: 48px;
  padding-inline: 15px;
  border-radius: 9px;
  background: #fcfdfb;
}
:deep(.el-input__inner) {
  font-size: 15px;
}
.entry-panel .el-button {
  width: 100%;
  height: 48px;
  margin-top: 8px;
  border-radius: 9px;
  background: #386749;
  border-color: #386749;
  font-size: 16px;
  font-weight: 600;
}
.entry-panel .el-button:hover {
  background: #2c533b;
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
  color: #69746c;
}
.entry-switch button {
  color: #326442;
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
  }
  .entry-scene {
    min-height: clamp(125px, 25dvh, 230px);
    background-position: center 52%;
    padding: 24px;
  }
  .entry-caption {
    display: none;
  }
  .entry-panel {
    align-items: start;
    padding: 36px 24px;
  }
  h2 {
    font-size: 26px;
  }
}
</style>
