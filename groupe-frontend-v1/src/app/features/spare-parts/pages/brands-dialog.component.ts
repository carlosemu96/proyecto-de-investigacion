import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';

import { Brand, brandKey } from '../../../core/models/spare-part.model';
import { BrandService } from '../../../core/services/brand.service';
import { PermissionService } from '../../../core/services/permission.service';
import { apiErrorMessage } from '../../../shared/utils/api-error';

/** Administración del catálogo estandarizado de marcas */
@Component({
  selector: 'app-brands-dialog',
  standalone: true,
  imports: [
    CommonModule, FormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatButtonModule,
    MatIconModule, MatSlideToggleModule, MatTooltipModule, MatSnackBarModule
  ],
  template: `
    <div class="p-4">
      <h2 mat-dialog-title>Catálogo de Marcas</h2>
      <mat-dialog-content>
        <p class="text-sm text-gray-600 mb-3">
          Los repuestos solo pueden usar marcas de esta lista. El sistema evita duplicados que solo difieren en
          mayúsculas, acentos, espacios o guiones (por ejemplo "BOSCH" y "Bosch").
        </p>

        <div class="flex gap-2 items-start" *ngIf="canManage">
          <mat-form-field class="flex-1" subscriptSizing="dynamic">
            <mat-label>Nueva marca</mat-label>
            <input matInput [(ngModel)]="newName" (keydown.enter)="add()" maxlength="60" />
            <mat-hint *ngIf="duplicate" class="text-red-600">Ya existe como "{{ duplicate.name }}"</mat-hint>
          </mat-form-field>
          <button mat-raised-button color="primary" class="mt-2" (click)="add()" [disabled]="!newName.trim() || !!duplicate">
            <mat-icon>add</mat-icon> Agregar
          </button>
        </div>

        <mat-form-field class="w-full mt-3" subscriptSizing="dynamic">
          <mat-label>Buscar</mat-label>
          <input matInput [(ngModel)]="search" />
          <mat-icon matSuffix>search</mat-icon>
        </mat-form-field>

        <div class="mt-2 max-h-80 overflow-y-auto divide-y divide-gray-100">
          <div *ngFor="let b of visibleBrands" class="flex items-center gap-2 py-1">
            <ng-container *ngIf="editingId === b.id; else viewMode">
              <mat-form-field class="flex-1" subscriptSizing="dynamic">
                <input matInput [(ngModel)]="editName" (keydown.enter)="saveRename(b)" />
              </mat-form-field>
              <button mat-icon-button matTooltip="Guardar" (click)="saveRename(b)"><mat-icon>check</mat-icon></button>
              <button mat-icon-button matTooltip="Cancelar" (click)="editingId = null"><mat-icon>close</mat-icon></button>
            </ng-container>
            <ng-template #viewMode>
              <span class="flex-1" [ngClass]="b.active ? '' : 'text-gray-400 line-through'">{{ b.name }}</span>
              <ng-container *ngIf="canManage">
                <mat-slide-toggle [checked]="b.active" (change)="toggle(b, $event.checked)" matTooltip="Activa"></mat-slide-toggle>
                <button mat-icon-button matTooltip="Renombrar (se actualizan los repuestos)" (click)="startRename(b)">
                  <mat-icon>edit</mat-icon>
                </button>
                <button mat-icon-button matTooltip="Eliminar (solo si no está en uso)" *ngIf="canDelete" (click)="remove(b)">
                  <mat-icon>delete</mat-icon>
                </button>
              </ng-container>
            </ng-template>
          </div>
          <p *ngIf="!visibleBrands.length" class="text-sm text-gray-400 py-4 text-center">Sin resultados</p>
        </div>
      </mat-dialog-content>
      <mat-dialog-actions class="flex justify-end mt-2">
        <button mat-button mat-dialog-close>Cerrar</button>
      </mat-dialog-actions>
    </div>
  `
})
export class BrandsDialogComponent implements OnInit {
  brands: Brand[] = [];
  newName = '';
  search = '';
  editingId: string | null = null;
  editName = '';
  canManage = false;
  canDelete = false;

  constructor(private brandService: BrandService, private permissions: PermissionService, private snackBar: MatSnackBar) {}

  get visibleBrands(): Brand[] {
    const key = brandKey(this.search);
    return this.brands.filter(b => !key || brandKey(b.name).includes(key));
  }

  get duplicate(): Brand | undefined {
    const key = brandKey(this.newName);
    return key ? this.brands.find(b => brandKey(b.name) === key) : undefined;
  }

  ngOnInit(): void {
    this.canManage = this.permissions.canManage();
    this.canDelete = this.permissions.canDelete();
    this.load();
  }

  load(): void {
    this.brandService.getAll().subscribe(brands => this.brands = [...brands]);
  }

  add(): void {
    const name = this.newName.trim();
    if (!name || this.duplicate) return;
    this.brandService.create(name).subscribe({
      next: brand => { this.newName = ''; this.toast(`Marca "${brand.name}" agregada`); this.load(); },
      error: err => this.toast(apiErrorMessage(err, 'No se pudo agregar la marca'))
    });
  }

  startRename(brand: Brand): void {
    this.editingId = brand.id;
    this.editName = brand.name;
  }

  saveRename(brand: Brand): void {
    this.brandService.update(brand.id, { name: this.editName }).subscribe({
      next: () => { this.editingId = null; this.toast('Marca renombrada; repuestos actualizados'); this.load(); },
      error: err => this.toast(apiErrorMessage(err, 'No se pudo renombrar la marca'))
    });
  }

  toggle(brand: Brand, active: boolean): void {
    this.brandService.update(brand.id, { active }).subscribe({
      next: () => this.load(),
      error: err => { this.toast(apiErrorMessage(err, 'No se pudo actualizar la marca')); this.load(); }
    });
  }

  remove(brand: Brand): void {
    this.brandService.delete(brand.id).subscribe({
      next: () => { this.toast('Marca eliminada'); this.load(); },
      error: err => this.toast(apiErrorMessage(err, 'No se pudo eliminar la marca'))
    });
  }

  private toast(message: string): void {
    this.snackBar.open(message, 'Cerrar', { duration: 3500 });
  }
}
