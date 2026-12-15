import { Component } from '@angular/core';
import { Router } from '@angular/router';
import { Logo } from '../../shared/components/logo/logo';
import { PageContainer } from '../../shared/components/page-container/page-container';

@Component({
  selector: 'app-profile-selection',
  imports: [Logo, PageContainer],
  templateUrl: './profile-selection.html',
})
export class ProfileSelection {
  constructor(private readonly router: Router) {}

  protected selectProfile(profile: 'client' | 'agence'): void {
    this.router.navigate(['/', profile]);
  }
}
