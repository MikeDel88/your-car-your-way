import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { BackLink } from '../../shared/components/back-link/back-link';
import { FormCard } from '../../shared/components/form-card/form-card';
import { Logo } from '../../shared/components/logo/logo';
import { PageContainer } from '../../shared/components/page-container/page-container';
import { AgencyAuthService } from '../identity/agency-auth.service';

@Component({
  selector: 'app-agence',
  imports: [ReactiveFormsModule, BackLink, FormCard, Logo, PageContainer],
  templateUrl: './agence.html',
})
export class Agence {
  private readonly formBuilder = new FormBuilder();
  private readonly agencyAuthService = inject(AgencyAuthService);
  private readonly router = inject(Router);

  protected readonly form = this.formBuilder.group({
    email: ['', [Validators.required, Validators.email]],
  });
  protected readonly loginError = signal(false);

  protected onSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.loginError.set(false);
    const email = this.form.controls.email.value ?? '';
    this.agencyAuthService.login(email).subscribe({
      next: () => {
        this.router.navigate(['/agence/dashboard']);
      },
      error: () => {
        this.loginError.set(true);
      },
    });
  }
}
