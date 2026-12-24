import { createApp } from 'vue';
import { createPinia } from 'pinia';
import {
  ArrowDown, ArrowRight, ArrowUp, Bell, Box, Check, CircleCheck, Clock,
  Close, Compass, Connection, Document, Filter, Goods, Grid, Star,
  HelpFilled, InfoFilled, Lightning, List, Lock, Menu, Operation, Picture,
  Plus, QuestionFilled, Refresh, Search, Switch, User, UserFilled,
} from '@element-plus/icons-vue';
import App from './App.vue';
import router from './router';
import './theme.scss';
import './styles.scss';

const app = createApp(App);
const icons = {
  ArrowDown, ArrowRight, ArrowUp, Bell, Box, Check, CircleCheck, Clock,
  Close, Compass, Connection, Document, Filter, Goods, Grid, Star,
  HelpFilled, InfoFilled, Lightning, List, Lock, Menu, Operation, Picture,
  Plus, QuestionFilled, Refresh, Search, Switch, User, UserFilled,
};

for (const [name, icon] of Object.entries(icons)) app.component(name, icon);

app.use(createPinia()).use(router).mount('#app');
