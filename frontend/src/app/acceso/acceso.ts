import { Component, ElementRef, inject, input, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { finalize } from 'rxjs';
import { aProblema } from '../nucleo/problema';
import { Sesion } from '../nucleo/sesion';

type Campo = 'usuario' | 'contrasena';

/** Pantalla de acceso (REQ-06, contrato §7.2). */
@Component({
  selector: 'app-acceso',
  imports: [ReactiveFormsModule],
  templateUrl: './acceso.html',
  styleUrl: './acceso.scss',
})
export class Acceso {
  private readonly sesion = inject(Sesion);
  private readonly router = inject(Router);

  /** Parámetros de la URL: página a la que volver y si se llega aquí porque la sesión ha caducado. */
  readonly volver = input<string>();
  readonly caducada = input<string>();

  protected readonly formulario = inject(NonNullableFormBuilder).group({
    usuario: ['', [Validators.required, Validators.maxLength(50)]],
    contrasena: ['', [Validators.required, Validators.maxLength(72)]],
  });
  protected readonly enviando = signal(false);
  protected readonly aviso = signal('');
  protected readonly errores = signal<Partial<Record<Campo, string>>>({});

  private readonly campoUsuario = viewChild.required<ElementRef<HTMLInputElement>>('usuario');
  private readonly campoContrasena = viewChild.required<ElementRef<HTMLInputElement>>('contrasena');

  protected entrar(): void {
    if (this.enviando()) {
      return;
    }
    this.aviso.set('');
    if (!this.validar()) {
      return;
    }

    const { usuario, contrasena } = this.formulario.getRawValue();
    this.enviando.set(true);
    this.sesion
      .entrar(usuario, contrasena)
      .pipe(finalize(() => this.enviando.set(false)))
      .subscribe({
        next: () => void this.router.navigateByUrl(this.volver() ?? '/', { replaceUrl: true }),
        error: (error: unknown) => this.mostrar(error),
      });
  }

  private validar(): boolean {
    const { usuario, contrasena } = this.formulario.getRawValue();
    const errores: Partial<Record<Campo, string>> = {};
    if (!usuario.trim()) {
      errores.usuario = 'Escribe tu usuario';
    } else if (this.formulario.controls.usuario.invalid) {
      errores.usuario = 'El usuario no puede tener más de 50 caracteres';
    }
    if (!contrasena.trim()) {
      errores.contrasena = 'Escribe tu contraseña';
    } else if (this.formulario.controls.contrasena.invalid) {
      errores.contrasena = 'La contraseña no puede tener más de 72 caracteres';
    }
    this.marcar(errores);
    return !errores.usuario && !errores.contrasena;
  }

  private mostrar(error: unknown): void {
    const problema = aProblema(error);
    this.aviso.set(problema.mensaje);

    if (problema.codigo === 'CREDENCIALES_INCORRECTAS') {
      this.formulario.controls.contrasena.reset();
      this.campoContrasena().nativeElement.focus();
      return;
    }
    const errores: Partial<Record<Campo, string>> = {};
    for (const { campo, mensaje } of problema.errores) {
      if (campo === 'usuario' || campo === 'contrasena') {
        errores[campo] = mensaje;
      }
    }
    this.marcar(errores);
  }

  /** Enseña los errores y lleva el foco al primer campo que falla (R4-08). */
  private marcar(errores: Partial<Record<Campo, string>>): void {
    this.errores.set(errores);
    if (errores.usuario) {
      this.campoUsuario().nativeElement.focus();
    } else if (errores.contrasena) {
      this.campoContrasena().nativeElement.focus();
    }
  }
}
