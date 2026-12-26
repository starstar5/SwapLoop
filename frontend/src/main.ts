import { createApp } from 'vue';
import { createPinia } from 'pinia';
import {
  ArrowDown, ArrowRight, ArrowUp, Bell, Box, Check, CircleCheck, Clock,
  Close, Compass, Connection, Document, Filter, Goods, Star,
  HelpFilled, InfoFilled, Lightning, List, Lock, Menu, Picture,
  Plus, QuestionFilled, Refresh, Search, Switch, User, UserFilled,
} from '@element-plus/icons-vue';
import App from './App.vue';
import router from './router';
import '@fontsource-variable/noto-sans-sc/index.css';
import './theme.scss';
import './styles.scss';

const app = createApp(App);
const icons = {
  ArrowDown, ArrowRight, ArrowUp, Bell, Box, Check, CircleCheck, Clock,
  Close, Compass, Connection, Document, Filter, Goods, Star,
  HelpFilled, InfoFilled, Lightning, List, Lock, Menu, Picture,
  Plus, QuestionFilled, Refresh, Search, Switch, User, UserFilled,
};

for (const [name, icon] of Object.entries(icons)) app.component(name, icon);

app.use(createPinia()).use(router).mount('#app');
