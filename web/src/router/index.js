import { createRouter, createWebHashHistory } from 'vue-router'
import GameView     from '../views/GameView.vue'
import ServicesView from '../views/ServicesView.vue'

export default createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/',         component: GameView,     name: 'game'     },
    { path: '/services', component: ServicesView, name: 'services' },
  ]
})
