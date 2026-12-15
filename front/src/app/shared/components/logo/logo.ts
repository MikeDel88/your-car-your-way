import { Component, input } from '@angular/core';

@Component({
  selector: 'app-logo',
  templateUrl: './logo.html',
})
export class Logo {
  readonly large = input(false);
}
