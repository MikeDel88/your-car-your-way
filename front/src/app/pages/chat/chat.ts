import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { Logo } from '../../shared/components/logo/logo';
import { ChatMessage } from '../../shared/models/chat';
import { AuthService } from '../../shared/services/auth.service';
import { ChatService } from '../../shared/services/chat.service';

@Component({
  selector: 'app-chat',
  imports: [ReactiveFormsModule, Logo],
  templateUrl: './chat.html',
})
export class Chat implements OnInit {
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);
  private readonly chatService = inject(ChatService);
  private readonly formBuilder = new FormBuilder();
  private readonly conversationId = crypto.randomUUID();

  protected readonly accountName = this.authService.getAccountName() ?? '';
  protected readonly messages = signal<ChatMessage[]>([]);
  protected readonly sending = signal(false);

  protected readonly form = this.formBuilder.group({
    message: ['', [Validators.required]],
  });

  ngOnInit(): void {
    if (!this.authService.isLoggedIn()) {
      this.router.navigate(['/client']);
    }
  }

  protected onSubmit(): void {
    if (this.form.invalid || this.sending()) {
      return;
    }

    const accountId = this.authService.getAccountId();
    if (!accountId) {
      this.router.navigate(['/client']);
      return;
    }

    const text = (this.form.controls.message.value ?? '').trim();
    if (!text) {
      return;
    }

    this.messages.update((current) => [...current, { author: 'user', text }]);
    this.form.reset();
    this.sending.set(true);

    this.chatService.sendMessage(this.conversationId, accountId, text).subscribe({
      next: (response) => {
        this.messages.update((current) => [...current, { author: 'bot', text: response.reply }]);
        this.sending.set(false);
      },
      error: () => {
        this.messages.update((current) => [
          ...current,
          { author: 'bot', text: "Une erreur est survenue, veuillez réessayer." },
        ]);
        this.sending.set(false);
      },
    });
  }

  protected logout(): void {
    this.authService.logout();
    this.router.navigate(['/client']);
  }
}
