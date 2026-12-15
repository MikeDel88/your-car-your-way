import { httpResource } from '@angular/common/http';
import { Service } from '@angular/core';
import { Agency } from '../models/agency';

@Service()
export class AgencyService {
  private readonly apiUrl = 'http://localhost:8080/agencies';

  readonly agencies = httpResource<Agency[]>(() => this.apiUrl, { defaultValue: [] });
}
