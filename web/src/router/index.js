import { createRouter, createWebHashHistory } from 'vue-router'
import GameView        from '../views/GameView.vue'
import ServicesView    from '../views/ServicesView.vue'
import AnalyticsView   from '../views/AnalyticsView.vue'
import TournamentView  from '../views/TournamentView.vue'

export default createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/',            component: GameView,       name: 'game'       },
    { path: '/services',    component: ServicesView,   name: 'services'   },
    { path: '/analytics',   component: AnalyticsView,  name: 'analytics'  },
    { path: '/tournament',  component: TournamentView, name: 'tournament' },
  ]
})
