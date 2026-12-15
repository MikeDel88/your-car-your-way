import { Component, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { BackLink } from '../../shared/components/back-link/back-link';
import { FormCard } from '../../shared/components/form-card/form-card';
import { Logo } from '../../shared/components/logo/logo';
import { PageContainer } from '../../shared/components/page-container/page-container';

@Component({
  selector: 'app-client',
  imports: [ReactiveFormsModule, BackLink, FormCard, Logo, PageContainer],
  templateUrl: './client.html',
})
export class Client {
  private readonly formBuilder = new FormBuilder();

  protected readonly form = this.formBuilder.group({
    email: ['', [Validators.required, Validators.email]],
  });
  protected readonly submitted = signal(false);

  protected onSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.submitted.set(true);
  }
}
