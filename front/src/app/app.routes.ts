import { Routes } from '@angular/router';
import { ProfileSelection } from './pages/profile-selection/profile-selection';
import { Client } from './features/identity/client';
import { Agence } from './features/catalog/agence';
import { AgencyDashboard } from './features/chat/agency-dashboard';
import { Chat } from './features/chat/chat';

export const routes: Routes = [
  { path: '', component: ProfileSelection },
  { path: 'client', component: Client },
  { path: 'client/chat', component: Chat },
  { path: 'agence', component: Agence },
  { path: 'agence/dashboard', component: AgencyDashboard },
];
