import { Component, Inject, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ReactiveFormsModule, FormBuilder, FormControl, FormGroup, Validators, AbstractControl, ValidationErrors } from '@angular/forms';
import { MatDialogModule, MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';

import { Vehicle } from '../../../core/models/vehicle.model';
import { CatalogBrand, VehicleCatalogService } from '../../../core/services/vehicle-catalog.service';
import { brandKey } from '../../../core/models/spare-part.model';
import { Customer } from '../../../core/models/customer.model';
import { CustomerService } from '../../../core/services/customer.service';

@Component({
  selector: 'app-vehicle-form',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatIconModule,
    MatAutocompleteModule
  ],
  template: `
    <div class="p-4">
      <h2 mat-dialog-title>{{ isEdit ? 'Editar Vehículo' : 'Agregar Vehículo' }}</h2>

      <mat-dialog-content>
        <form [formGroup]="form" class="grid grid-cols-1 gap-4 mt-2">

          <mat-form-field class="w-full">
            <mat-label>Patente</mat-label>
            <input matInput formControlName="plate" placeholder="ABC-1234" />
            <mat-error *ngIf="form.get('plate')?.hasError('required')">La patente es obligatoria</mat-error>
            <mat-error *ngIf="form.get('plate')?.hasError('duplicate')">Esta patente ya fue agregada</mat-error>
          </mat-form-field>

          <div class="grid grid-cols-2 gap-4">
            <mat-form-field class="w-full">
              <mat-label>Marca</mat-label>
              <input matInput formControlName="brand" [matAutocomplete]="brandAuto" (blur)="canonicalizeBrand()"
                     placeholder="Escriba o elija la marca" autocomplete="off" />
              <mat-icon matSuffix>directions_car</mat-icon>
              <mat-autocomplete #brandAuto="matAutocomplete" (optionSelected)="onBrandSelected()">
                <mat-option *ngFor="let b of filteredBrands" [value]="b.brand">
                  {{ b.brand }} <span class="text-xs text-gray-400">({{ b.models.length }} modelos)</span>
                </mat-option>
              </mat-autocomplete>
              <mat-hint>{{ catalog.length }} marcas en el catálogo</mat-hint>
              <mat-error *ngIf="form.get('brand')?.hasError('required')">La marca es obligatoria</mat-error>
              <mat-error *ngIf="form.get('brand')?.hasError('notInCatalog')">Elija una marca de la lista</mat-error>
            </mat-form-field>

            <mat-form-field class="w-full">
              <mat-label>Modelo</mat-label>
              <input matInput formControlName="model" [matAutocomplete]="modelAuto" (blur)="canonicalizeModel()"
                     [placeholder]="selectedBrand ? 'Escriba para buscar entre ' + selectedBrand.models.length + ' modelos' : 'Elija primero la marca'"
                     autocomplete="off" />
              <mat-autocomplete #modelAuto="matAutocomplete">
                <mat-option *ngFor="let m of filteredModels" [value]="m">{{ m }}</mat-option>
              </mat-autocomplete>
              <mat-hint *ngIf="selectedBrand && modelIsCustom">Modelo fuera del catálogo: se guardará como lo escribió</mat-hint>
              <mat-error *ngIf="form.get('model')?.hasError('required')">El modelo es obligatorio</mat-error>
            </mat-form-field>
          </div>

          <mat-form-field class="w-full">
            <mat-label>Año</mat-label>
            <input matInput type="number" formControlName="year" placeholder="2020" />
            <mat-error *ngIf="form.get('year')?.hasError('required')">El año es obligatorio</mat-error>
          </mat-form-field>

          <mat-form-field class="w-full">
            <mat-label>Kilometraje Actual (km)</mat-label>
            <input matInput type="number" formControlName="currentMileage" />
            <mat-error *ngIf="form.get('currentMileage')?.hasError('required')">El kilometraje es obligatorio</mat-error>
          </mat-form-field>

          <mat-form-field class="w-full">
            <mat-label>Estado</mat-label>
            <mat-select formControlName="status">
              <mat-option value="ACTIVE">Activo</mat-option>
              <mat-option value="MAINTENANCE">En Mantenimiento</mat-option>
              <mat-option value="INACTIVE">Inactivo</mat-option>
            </mat-select>
          </mat-form-field>

          <mat-form-field class="w-full">
            <mat-label>Combustible</mat-label>
            <mat-select formControlName="fuelType">
              <mat-option value="">Sin especificar</mat-option>
              <mat-option value="GASOLINA">Gasolina</mat-option>
              <mat-option value="DIESEL">Diésel</mat-option>
              <mat-option value="GAS">Gas (GNV)</mat-option>
              <mat-option value="ELECTRICO">Eléctrico / híbrido</mat-option>
            </mat-select>
          </mat-form-field>

          <mat-form-field class="w-full">
            <mat-label>Cliente propietario</mat-label>
            <input matInput [formControl]="ownerQuery" [matAutocomplete]="ownerAuto" autocomplete="off"
                   placeholder="Escriba nombre, cédula o RIF" />
            <mat-icon matPrefix class="!mr-1 text-gray-400">person</mat-icon>
            <button mat-icon-button matSuffix type="button" *ngIf="selectedOwner" (click)="clearOwner()"
                    aria-label="Quitar propietario">
              <mat-icon>close</mat-icon>
            </button>
            <mat-autocomplete #ownerAuto="matAutocomplete" [displayWith]="ownerLabel"
                              (optionSelected)="onOwnerSelected($event.option.value)">
              <mat-option *ngFor="let c of filteredCustomers" [value]="c">
                <span>{{ c.name }}</span>
                <span class="text-xs text-gray-500 ml-1">{{ c.documentId }}</span>
              </mat-option>
              <mat-option *ngIf="!filteredCustomers.length" disabled>
                Sin coincidencias: regístrelo en Clientes
              </mat-option>
            </mat-autocomplete>
            <mat-hint *ngIf="selectedOwner">
              Recibirá los avisos de mantenimiento{{ selectedOwner.email ? ' en ' + selectedOwner.email : '' }}
              {{ !selectedOwner.email && !selectedOwner.phone ? '(sin correo ni teléfono registrados)' : '' }}
            </mat-hint>
            <mat-hint *ngIf="!selectedOwner && data?.owner">Propietario anterior sin ficha: {{ data?.owner }}</mat-hint>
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
export class VehicleFormComponent implements OnInit, OnDestroy {
  form!: FormGroup;
  existingPlates: string[] = [];
  catalog: CatalogBrand[] = [];
  filteredBrands: CatalogBrand[] = [];
  filteredModels: string[] = [];
  selectedBrand: CatalogBrand | null = null;

  customers: Customer[] = [];
  filteredCustomers: Customer[] = [];
  selectedOwner: Customer | null = null;
  ownerQuery = new FormControl<Customer | string>('');

  private destroy$ = new Subject<void>();

  ownerLabel = (value: Customer | string | null): string =>
    typeof value === 'string' ? value : value?.name ?? '';

  onOwnerSelected(customer: Customer): void {
    this.selectedOwner = customer;
    this.form.patchValue({ ownerId: customer.id, owner: customer.name });
  }

  clearOwner(): void {
    this.selectedOwner = null;
    this.ownerQuery.setValue('', { emitEvent: false });
    this.form.patchValue({ ownerId: null });
  }

  /** true si el modelo escrito no está en la lista de la marca */
  get modelIsCustom(): boolean {
    const key = brandKey(this.form.get('model')?.value);
    return !!key && !!this.selectedBrand && !this.selectedBrand.models.some(m => brandKey(m) === key);
  }

  get isEdit(): boolean {
    return !!this.data;
  }

  constructor(
    private fb: FormBuilder,
    private dialogRef: MatDialogRef<VehicleFormComponent>,
    private catalogService: VehicleCatalogService,
    private customerService: CustomerService,
    @Inject(MAT_DIALOG_DATA) public data: Vehicle | null
  ) {}

  ngOnInit(): void {
    this.form = this.fb.group({
      plate:          [this.data?.plate ?? '',          [Validators.required, this.duplicatePlateValidator]],
      brand:          [this.data?.brand ?? '',          [Validators.required, (c: AbstractControl) => this.brandInCatalog(c)]],
      model:          [this.data?.model ?? '',          Validators.required],
      year:           [this.data?.year ?? new Date().getFullYear(), Validators.required],
      currentMileage: [this.data?.currentMileage ?? 0, Validators.required],
      status:         [this.data?.status ?? 'ACTIVE'],
      fuelType:       [this.data?.fuelType ?? ''],
      owner:          [this.data?.owner ?? ''],
      ownerId:        [this.data?.ownerId ?? null]
    });

    this.ownerQuery.valueChanges.pipe(takeUntil(this.destroy$)).subscribe(value => {
      if (typeof value !== 'string') return;
      const key = brandKey(value);
      this.filteredCustomers = this.customers
        .filter(c => !key || brandKey(c.name).includes(key) || brandKey(c.documentId ?? '').includes(key))
        .slice(0, 30);
      // Si el usuario borra el texto se quita el propietario.
      if (!value.trim() && this.selectedOwner) this.clearOwner();
    });
    this.customerService.getAll().pipe(takeUntil(this.destroy$)).subscribe(list => {
      this.customers = list;
      this.filteredCustomers = list.slice(0, 30);
      this.selectedOwner = list.find(c => c.id === this.data?.ownerId) ?? null;
      if (this.selectedOwner) this.ownerQuery.setValue(this.selectedOwner, { emitEvent: false });
    });

    const brandControl = this.form.get('brand')!;
    const modelControl = this.form.get('model')!;

    brandControl.valueChanges.pipe(takeUntil(this.destroy$)).subscribe((value: string) => {
      const key = brandKey(value);
      this.filteredBrands = this.catalog.filter(b => !key || brandKey(b.brand).includes(key));
      this.updateSelectedBrand();
    });
    modelControl.valueChanges.pipe(takeUntil(this.destroy$)).subscribe(() => this.filterModels());

    this.catalogService.getCatalog().pipe(takeUntil(this.destroy$)).subscribe(catalog => {
      this.catalog = catalog;
      this.filteredBrands = catalog;
      this.updateSelectedBrand();
      brandControl.updateValueAndValidity({ emitEvent: false });
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  /** Al elegir otra marca se limpia el modelo si no pertenece a ella */
  onBrandSelected(): void {
    this.updateSelectedBrand();
    const model = this.form.get('model')!;
    if (this.selectedBrand && model.value && this.modelIsCustom) {
      model.setValue('');
    }
    this.filterModels();
  }

  canonicalizeBrand(): void {
    const control = this.form.get('brand')!;
    const match = this.catalog.find(b => brandKey(b.brand) === brandKey(control.value));
    if (match && match.brand !== control.value) control.setValue(match.brand);
  }

  canonicalizeModel(): void {
    const control = this.form.get('model')!;
    const match = this.selectedBrand?.models.find(m => brandKey(m) === brandKey(control.value));
    if (match && match !== control.value) control.setValue(match);
  }

  private updateSelectedBrand(): void {
    const key = brandKey(this.form.get('brand')!.value);
    this.selectedBrand = this.catalog.find(b => brandKey(b.brand) === key) ?? null;
    this.filterModels();
  }

  private filterModels(): void {
    const key = brandKey(this.form.get('model')!.value);
    const models = this.selectedBrand?.models ?? [];
    this.filteredModels = models.filter(m => !key || brandKey(m).includes(key));
  }

  /** La marca debe ser del catálogo; al editar se respeta una marca antigua ya guardada */
  private brandInCatalog(control: AbstractControl): ValidationErrors | null {
    const key = brandKey(control.value);
    if (!key || !this.catalog.length) return null;
    if (this.data && brandKey(this.data.brand) === key) return null;
    return this.catalog.some(b => brandKey(b.brand) === key) ? null : { notInCatalog: true };
  }

  submit(): void {
    this.canonicalizeBrand();
    this.canonicalizeModel();
    if (this.form.valid) {
      const value = this.isEdit
        ? { ...this.form.value, id: this.data!.id }
        : this.form.value;
      this.dialogRef.close(value);
    }
  }

  cancel(): void {
    this.dialogRef.close(null);
  }

  private duplicatePlateValidator = (control: AbstractControl): ValidationErrors | null => {
    const plate = (control.value ?? '').trim().toLowerCase();
    const ownPlate = this.data?.plate.trim().toLowerCase();
    return plate && plate !== ownPlate && this.existingPlates.includes(plate)
      ? { duplicate: true }
      : null;
  };
}