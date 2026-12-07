import { Component } from '@angular/core';
import { Transferir } from './features/transferir/transferir';

@Component({
  imports: [Transferir],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App {}
