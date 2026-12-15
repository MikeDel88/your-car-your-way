import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { BackLink } from '../../shared/components/back-link/back-link';
import { FormCard } from '../../shared/components/form-card/form-card';
import { Logo } from '../../shared/components/logo/logo';
import { PageContainer } from '../../shared/components/page-container/page-container';
import { AgencyService } from '../../shared/services/agency.service';

@Component({
  selector: 'app-agence',
  imports: [ReactiveFormsModule, BackLink, FormCard, Logo, PageContainer],
  templateUrl: './agence.html',
})
export class Agence {
  private readonly formBuilder = new FormBuilder();
  private readonly agencyService = inject(AgencyService);

  protected readonly form = this.formBuilder.group({
    agencyId: ['', [Validators.required]],
  });
  protected readonly submitted = signal(false);
  protected readonly agencies = this.agencyService.agencies;

  protected onSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.submitted.set(true);
  }
}
