import { Routes } from '@angular/router';
import { ProfileSelection } from './pages/profile-selection/profile-selection';
import { Client } from './pages/client/client';
import { Agence } from './pages/agence/agence';

export const routes: Routes = [
  { path: '', component: ProfileSelection },
  { path: 'client', component: Client },
  { path: 'agence', component: Agence },
];
