import { Component, Input, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { Logo } from '../../shared/components/logo/logo';
import { ChatAuthor, ChatMessage } from './chat.model';
import { AuthService } from '../identity/auth.service';
import { ChatService } from './chat.service';

const AUTHOR_LABELS: Record<ChatAuthor, string> = {
  user: 'Client',
  ai: 'Assistant IA',
  agency: 'Agence',
};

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

  /**
   * Qui regarde cet écran (le client ou, plus tard, l'agence) : détermine quels messages sont
   * affichés comme "les miens" (à droite) par opposition à ceux de l'autre partie — ne pas
   * coder en dur `'user'` dans le template, ce composant doit pouvoir être vu depuis les deux
   * points de vue une fois la participation de l'agence implémentée.
   */
  @Input() viewerRole: ChatAuthor = 'user';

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
        this.messages.update((current) => [...current, { author: 'ai', text: response.reply }]);
        this.sending.set(false);
      },
      error: () => {
        this.messages.update((current) => [
          ...current,
          { author: 'ai', text: "Une erreur est survenue, veuillez réessayer." },
        ]);
        this.sending.set(false);
      },
    });
  }

  protected logout(): void {
    this.authService.logout();
    this.router.navigate(['/client']);
  }

  protected authorLabel(author: ChatAuthor): string {
    return AUTHOR_LABELS[author];
  }

  protected isOwnMessage(author: ChatAuthor): boolean {
    return author === this.viewerRole;
  }
}
