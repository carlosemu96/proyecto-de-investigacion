import { Component, Inject, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { AbstractControl, ReactiveFormsModule, FormBuilder, FormGroup, ValidationErrors, Validators } from '@angular/forms';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { MatDialogModule, MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatSelectModule } from '@angular/material/select';
import { MatAutocompleteModule, MatAutocompleteSelectedEvent } from '@angular/material/autocomplete';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';

import { Brand, PART_CATEGORIES, PartCategoryOption, SparePart, brandKey } from '../../../core/models/spare-part.model';
import { SparePartService } from '../../../core/services/spare-part.service';
import { BrandService } from '../../../core/services/brand.service';
import { PermissionService } from '../../../core/services/permission.service';
import { apiErrorMessage } from '../../../shared/utils/api-error';

const NEW_BRAND = '__nueva_marca__';

@Component({
  selector: 'app-parts-form',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatSelectModule,
    MatAutocompleteModule,
    MatIconModule,
    MatSnackBarModule
  ],
  template: `
    <div class="p-4">
      <h2 mat-dialog-title>{{ isEdit ? 'Editar Repuesto' : 'Agregar Repuesto' }}</h2>

      <mat-dialog-content>
        <form [formGroup]="form" class="grid grid-cols-1 gap-4 mt-2">

          <div class="grid grid-cols-2 gap-4">
            <mat-form-field class="w-full">
              <mat-label>SKU</mat-label>
              <input matInput formControlName="sku" placeholder="FLT-001" class="uppercase" />
              <mat-error *ngIf="form.get('sku')?.hasError('required')">Obligatorio</mat-error>
            </mat-form-field>

            <mat-form-field class="w-full">
              <mat-label>Categoría</mat-label>
              <mat-select formControlName="category">
                <mat-option *ngFor="let c of categories" [value]="c.code">{{ c.label }}</mat-option>
              </mat-select>
              <mat-hint *ngIf="legacyCategory">Antes: "{{ legacyCategory }}". Elija una categoría del catálogo</mat-hint>
              <mat-error *ngIf="form.get('category')?.hasError('required')">Seleccione una categoría</mat-error>
            </mat-form-field>
          </div>

          <mat-form-field class="w-full">
            <mat-label>Nombre</mat-label>
            <input matInput formControlName="name" placeholder="Filtro de aceite" />
            <mat-error *ngIf="form.get('name')?.hasError('required')">Obligatorio</mat-error>
          </mat-form-field>

          <mat-form-field class="w-full">
            <mat-label>Marca</mat-label>
            <input matInput formControlName="brand" [matAutocomplete]="brandAuto" (blur)="canonicalizeBrand()"
                   placeholder="Escriba para buscar en el catálogo" autocomplete="off" />
            <mat-icon matSuffix>sell</mat-icon>
            <mat-autocomplete #brandAuto="matAutocomplete" (optionSelected)="onBrandSelected($event)">
              <mat-option *ngFor="let b of filteredBrands" [value]="b.name">{{ b.name }}</mat-option>
              <mat-option *ngIf="canAddBrand" [value]="newBrandValue">
                <mat-icon>add_circle</mat-icon> Agregar "{{ typedBrand }}" al catálogo
              </mat-option>
            </mat-autocomplete>
            <mat-hint>Solo marcas del catálogo estandarizado ({{ brands.length }} registradas)</mat-hint>
            <mat-error *ngIf="form.get('brand')?.hasError('required')">Seleccione la marca</mat-error>
            <mat-error *ngIf="form.get('brand')?.hasError('notInCatalog')">
              La marca no está en el catálogo{{ canManage ? ': elija "Agregar" para registrarla' : '' }}
            </mat-error>
          </mat-form-field>

          <div class="grid grid-cols-3 gap-4">
            <mat-form-field class="w-full">
              <mat-label>{{ isEdit ? 'Stock' : 'Stock inicial' }}</mat-label>
              <input matInput type="number" min="0" formControlName="stock" />
              <mat-hint>{{ isEdit ? 'Un cambio se registra como ajuste en el kardex' : 'Saldo inicial del kardex' }}</mat-hint>
              <mat-error>Mínimo 0</mat-error>
            </mat-form-field>

            <mat-form-field class="w-full">
              <mat-label>Stock Mínimo</mat-label>
              <input matInput type="number" min="0" formControlName="minStock" />
              <mat-error>Mínimo 0</mat-error>
            </mat-form-field>

            <mat-form-field class="w-full">
              <mat-label>Costo Unitario</mat-label>
              <input matInput type="number" min="0" step="0.01" formControlName="unitCost" />
              <span matTextPrefix>$&nbsp;</span>
              <mat-hint *ngIf="costLocked">Promedio ponderado del kardex</mat-hint>
              <mat-error>Mínimo 0</mat-error>
            </mat-form-field>
          </div>

          <mat-form-field class="w-full">
            <mat-label>Tiempo de entrega del proveedor (días)</mat-label>
            <input matInput type="number" min="0" formControlName="leadTimeDays" placeholder="Usar el general" />
            <mat-hint>Se usa en el punto de reorden (EOQ). Vacío = valor general de inventario.</mat-hint>
            <mat-error>Mínimo 0</mat-error>
          </mat-form-field>

        </form>
      </mat-dialog-content>

      <mat-dialog-actions class="flex justify-end gap-2 mt-2">
        <button mat-button (click)="cancel()">Cancelar</button>
        <button mat-raised-button color="primary" (click)="submit()" [disabled]="form.invalid">
          {{ isEdit ? 'Actualizar' : 'Crear' }}
        </button>
      </mat-dialog-actions>
    </div>
  `
})
export class PartsFormComponent implements OnInit, OnDestroy {
  form!: FormGroup;
  categories: PartCategoryOption[] = PART_CATEGORIES;
  brands: Brand[] = [];
  filteredBrands: Brand[] = [];
  typedBrand = '';
  legacyCategory = '';
  canManage = false;
  readonly newBrandValue = NEW_BRAND;

  private destroy$ = new Subject<void>();

  get isEdit(): boolean {
    return !!this.data;
  }

  /** Con existencias el costo lo calcula el kardex (se cambia registrando compras). */
  get costLocked(): boolean {
    return this.isEdit && (this.data?.stock ?? 0) > 0;
  }

  /** Muestra la opción "Agregar" si lo escrito no coincide con ninguna marca */
  get canAddBrand(): boolean {
    const key = brandKey(this.typedBrand);
    return this.canManage && !!key && !this.brands.some(b => b.normalizedKey === key || brandKey(b.name) === key);
  }

  constructor(
    private fb: FormBuilder,
    private dialogRef: MatDialogRef<PartsFormComponent>,
    private sparePartService: SparePartService,
    private brandService: BrandService,
    private permissions: PermissionService,
    private snackBar: MatSnackBar,
    @Inject(MAT_DIALOG_DATA) public data: SparePart | null
  ) {}

  ngOnInit(): void {
    this.canManage = this.permissions.canManage();
    const category = this.data?.category ?? '';
    const inCatalog = this.categories.some(c => c.code === category);
    this.legacyCategory = category && !inCatalog ? category : '';

    this.form = this.fb.group({
      sku:      [this.data?.sku ?? '', Validators.required],
      name:     [this.data?.name ?? '', Validators.required],
      category: [inCatalog ? category : '', Validators.required],
      brand:    [this.data?.brand ?? '', [Validators.required, (c: AbstractControl) => this.brandInCatalog(c)]],
      stock:    [this.data?.stock ?? 0, [Validators.required, Validators.min(0)]],
      minStock: [this.data?.minStock ?? 0, [Validators.required, Validators.min(0)]],
      unitCost: [{ value: this.data?.unitCost ?? 0, disabled: this.costLocked }, [Validators.required, Validators.min(0)]],
      leadTimeDays: [this.data?.leadTimeDays ?? null, [Validators.min(0)]]
    });

    this.form.get('brand')!.valueChanges
      .pipe(takeUntil(this.destroy$))
      .subscribe((value: string) => {
        if (value === NEW_BRAND) return;
        this.typedBrand = value ?? '';
        this.filterBrands();
      });

    this.sparePartService.getCategoryCatalog()
      .pipe(takeUntil(this.destroy$))
      .subscribe(catalog => this.categories = catalog);

    this.brandService.getAll(true)
      .pipe(takeUntil(this.destroy$))
      .subscribe(brands => {
        this.brands = brands;
        this.typedBrand = this.form.get('brand')!.value ?? '';
        this.filterBrands();
        this.canonicalizeBrand();
        this.form.get('brand')!.updateValueAndValidity();
      });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  onBrandSelected(event: MatAutocompleteSelectedEvent): void {
    if (event.option.value !== NEW_BRAND) return;
    const name = this.typedBrand.trim();
    this.form.get('brand')!.setValue(name, { emitEvent: false });
    this.brandService.create(name).subscribe({
      next: brand => {
        this.brands = [...this.brands, brand].sort((a, b) => a.name.localeCompare(b.name));
        this.form.get('brand')!.setValue(brand.name);
        this.snackBar.open(`Marca "${brand.name}" agregada al catálogo`, 'Cerrar', { duration: 2500 });
      },
      error: err => this.snackBar.open(apiErrorMessage(err, 'No se pudo agregar la marca'), 'Cerrar', { duration: 4000 })
    });
  }

  /** Reemplaza lo escrito por el nombre oficial de la marca (p. ej. "bosch" → "Bosch") */
  canonicalizeBrand(): void {
    const control = this.form.get('brand')!;
    const key = brandKey(control.value);
    const match = this.brands.find(b => (b.normalizedKey || brandKey(b.name)) === key);
    if (match && match.name !== control.value) {
      control.setValue(match.name);
    }
  }

  submit(): void {
    this.canonicalizeBrand();
    if (this.form.valid) {
      const raw = this.form.getRawValue();
      const value = { ...raw, sku: String(raw.sku).trim().toUpperCase(), name: String(raw.name).trim().replace(/\s+/g, ' ') };
      this.dialogRef.close(this.isEdit ? { ...value, id: this.data!.id } : value);
    }
  }

  cancel(): void {
    this.dialogRef.close(null);
  }

  private filterBrands(): void {
    const key = brandKey(this.typedBrand);
    this.filteredBrands = this.brands
      .filter(b => !key || brandKey(b.name).includes(key))
      .slice(0, 50);
  }

  private brandInCatalog(control: AbstractControl): ValidationErrors | null {
    const key = brandKey(control.value);
    if (!key || !this.brands.length) return null;
    return this.brands.some(b => (b.normalizedKey || brandKey(b.name)) === key) ? null : { notInCatalog: true };
  }
}
