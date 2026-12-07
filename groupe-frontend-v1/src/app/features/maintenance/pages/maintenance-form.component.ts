import { Component, Inject, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { AbstractControl, FormArray, FormBuilder, FormControl, FormGroup, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { MatDialogModule, MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatIconModule } from '@angular/material/icon';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { fromIsoDate, startOfToday, toIsoDate } from '../../../shared/utils/date-utils';

import { MaintenanceRecord } from '../../../core/models/maintenance-record.model';
import { Vehicle } from '../../../core/models/vehicle.model';
import { VehicleService } from '../../../core/services/vehicle.service';
import { MaintenancePlanService } from '../../../core/services/maintenance-plan.service';
import { SparePartService } from '../../../core/services/spare-part.service';
import { SparePart } from '../../../core/models/spare-part.model';

@Component({
  selector: 'app-maintenance-form',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    MatDialogModule,
    MatAutocompleteModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatProgressSpinnerModule,
    MatIconModule,
    MatDatepickerModule
  ],
  template: `
    <div class="p-4">
      <h2 mat-dialog-title>{{ isEdit ? 'Editar Registro de Mantenimiento' : 'Nuevo Registro de Mantenimiento' }}</h2>

      <mat-dialog-content>
        <form [formGroup]="form" class="grid grid-cols-1 gap-4 mt-2">

          <mat-form-field class="w-full">
            <mat-label>Vehículo</mat-label>
            <input
              matInput
              [formControl]="vehicleSearchControl"
              [matAutocomplete]="vehicleAuto"
              placeholder="Buscar por placa, marca, modelo, año, estado o ID" />
            <mat-progress-spinner
              *ngIf="loadingVehicles"
              matSuffix
              diameter="20"
              mode="indeterminate" />
            <mat-autocomplete #vehicleAuto="matAutocomplete" (optionSelected)="onVehicleSelected($event.option.value)">
              <mat-option *ngFor="let vehicle of filteredVehicles" [value]="vehicle.id">
                <div class="flex flex-col leading-tight py-1">
                  <span>{{ vehicleLabel(vehicle) }}</span>
                  <span class="text-xs text-gray-500">ID {{ vehicle.id }} - {{ vehicle.status }}</span>
                </div>
              </mat-option>
              <mat-option *ngIf="!loadingVehicles && filteredVehicles.length === 0" disabled>
                No se encontraron vehículos
              </mat-option>
            </mat-autocomplete>
            <mat-hint *ngIf="vehicleLoadError" class="text-red-600">{{ vehicleLoadError }}</mat-hint>
            <mat-error *ngIf="form.get('vehicleId')?.hasError('required')">Seleccione un vehículo existente</mat-error>
            <mat-error *ngIf="form.get('vehicleId')?.hasError('unknownVehicle')">Seleccione un vehículo de la lista</mat-error>
          </mat-form-field>

          <mat-form-field class="w-full">
            <mat-label>Tipo</mat-label>
            <mat-select formControlName="type">
              <mat-option value="PREVENTIVE">Preventivo</mat-option>
              <mat-option value="PREDICTIVE">Predictivo</mat-option>
              <mat-option value="CORRECTIVE">Correctivo</mat-option>
            </mat-select>
          </mat-form-field>

          <mat-form-field class="w-full">
            <mat-label>Componentes intervenidos</mat-label>
            <mat-select formControlName="components" multiple>
              <mat-option *ngFor="let c of componentOptions" [value]="c">{{ c }}</mat-option>
            </mat-select>
            <mat-hint>Se usan para calcular el próximo mantenimiento de cada componente</mat-hint>
          </mat-form-field>

          <mat-form-field class="w-full" *ngIf="form.get('type')?.value === 'CORRECTIVE'">
            <mat-label>Falla reportada</mat-label>
            <textarea matInput formControlName="failureDescription" rows="2"></textarea>
          </mat-form-field>

          <div class="grid grid-cols-2 gap-4">
            <mat-form-field class="w-full">
              <mat-label>Fecha de ingreso / planificada</mat-label>
              <input matInput [matDatepicker]="plannedPicker" formControlName="plannedDate" placeholder="dd/mm/aaaa" />
              <mat-datepicker-toggle matIconSuffix [for]="plannedPicker"></mat-datepicker-toggle>
              <mat-datepicker #plannedPicker></mat-datepicker>
              <mat-error *ngIf="form.get('plannedDate')?.hasError('required')">Obligatorio</mat-error>
              <mat-error *ngIf="form.get('plannedDate')?.hasError('matDatepickerParse')">Use el formato dd/mm/aaaa</mat-error>
            </mat-form-field>

            <mat-form-field class="w-full">
              <mat-label>Fecha de cierre</mat-label>
              <input matInput [matDatepicker]="completedPicker" formControlName="completedDate" placeholder="dd/mm/aaaa"
                     [min]="form.get('plannedDate')?.value" [max]="today" />
              <mat-datepicker-toggle matIconSuffix [for]="completedPicker"></mat-datepicker-toggle>
              <mat-datepicker #completedPicker></mat-datepicker>
              <mat-error *ngIf="form.get('completedDate')?.hasError('matDatepickerMin')">No puede ser anterior a la fecha de ingreso</mat-error>
              <mat-error *ngIf="form.get('completedDate')?.hasError('matDatepickerMax')">No puede ser una fecha futura</mat-error>
              <mat-error *ngIf="form.get('completedDate')?.hasError('matDatepickerParse')">Use el formato dd/mm/aaaa</mat-error>
              <mat-hint>Se completa al cerrar la orden</mat-hint>
            </mat-form-field>
          </div>

          <mat-form-field class="w-full">
            <mat-label>Mecánico responsable</mat-label>
            <input matInput formControlName="mechanic" />
          </mat-form-field>

          <mat-form-field class="w-full">
            <mat-label>Kilometraje al Servicio (km)</mat-label>
            <input matInput type="number" formControlName="mileageAtService" />
          </mat-form-field>

          <!-- Repuestos utilizados -->
          <div class="border border-gray-200 rounded p-3">
            <div class="flex justify-between items-center mb-2">
              <span class="text-sm font-medium text-gray-700">Repuestos utilizados</span>
              <button mat-stroked-button type="button" (click)="addPart()" [disabled]="inventoryLocked">
                <mat-icon>add</mat-icon> Agregar
              </button>
            </div>
            <p *ngIf="inventoryLocked" class="text-xs text-gray-500 mb-2">Los repuestos ya fueron descontados del inventario y no pueden modificarse.</p>
            <div formArrayName="parts" class="space-y-2">
              <div *ngFor="let row of partsArray.controls; let i = index" [formGroupName]="i" class="grid grid-cols-12 gap-2 items-center">
                <mat-form-field class="col-span-7" subscriptSizing="dynamic">
                  <mat-label>Repuesto</mat-label>
                  <mat-select formControlName="sparePartId">
                    <mat-option *ngFor="let sp of spareParts" [value]="sp.id">{{ sp.sku }} · {{ sp.name }}{{ sp.brand ? " · " + sp.brand : "" }} (stock {{ sp.stock }})</mat-option>
                  </mat-select>
                </mat-form-field>
                <mat-form-field class="col-span-3" subscriptSizing="dynamic">
                  <mat-label>Cant.</mat-label>
                  <input matInput type="number" min="1" formControlName="quantity" />
                </mat-form-field>
                <button mat-icon-button type="button" class="col-span-2" (click)="removePart(i)" [disabled]="inventoryLocked">
                  <mat-icon>delete</mat-icon>
                </button>
              </div>
            </div>
            <p *ngIf="partsCost > 0" class="text-xs text-gray-500 mt-2">Costo de repuestos: {{ partsCost | currency }}. Al marcar la orden como Completada se descuentan del inventario.</p>
          </div>

          <mat-form-field class="w-full">
            <mat-label>Costo Total</mat-label>
            <input matInput type="number" formControlName="totalCost" />
            <mat-hint>Si se deja en 0 se calcula con el costo de los repuestos</mat-hint>
          </mat-form-field>

          <mat-form-field class="w-full">
            <mat-label>Estado</mat-label>
            <mat-select formControlName="status">
              <mat-option value="PLANNED">Planificado</mat-option>
              <mat-option value="IN_PROGRESS">En Progreso</mat-option>
              <mat-option value="COMPLETED">Completado</mat-option>
              <mat-option value="OVERDUE">Vencido</mat-option>
              <mat-option value="CANCELLED">Cancelado</mat-option>
            </mat-select>
          </mat-form-field>

          <mat-form-field class="w-full">
            <mat-label>Notas</mat-label>
            <textarea matInput formControlName="notes" rows="3"></textarea>
          </mat-form-field>

        </form>
      </mat-dialog-content>

      <mat-dialog-actions class="flex justify-end gap-2 mt-2">
        <button mat-button (click)="cancel()">Cancelar</button>
        <button mat-raised-button color="primary" (click)="submit()" [disabled]="form.invalid || loadingVehicles">
          {{ isEdit ? 'Actualizar' : 'Crear' }}
        </button>
      </mat-dialog-actions>
    </div>
  `
})
export class MaintenanceFormComponent implements OnInit, OnDestroy {
  form!: FormGroup;
  vehicleSearchControl = new FormControl('', { nonNullable: true });
  vehicles: Vehicle[] = [];
  filteredVehicles: Vehicle[] = [];
  loadingVehicles = false;
  vehicleLoadError = '';

  componentOptions: string[] = [];
  today = startOfToday();
  spareParts: SparePart[] = [];

  private selectedVehicle: Vehicle | null = null;
  private destroy$ = new Subject<void>();

  get isEdit(): boolean {
    return !!this.data;
  }

  constructor(
    private fb: FormBuilder,
    private vehicleService: VehicleService,
    private planService: MaintenancePlanService,
    private sparePartService: SparePartService,
    private dialogRef: MatDialogRef<MaintenanceFormComponent>,
    @Inject(MAT_DIALOG_DATA) public data: MaintenanceRecord | null
  ) {}

  ngOnInit(): void {
    this.form = this.fb.group({
      vehicleId:        [this.data?.vehicleId ?? '',         [Validators.required, (control: AbstractControl) => this.existingVehicleValidator(control)]],
      type:             [this.data?.type ?? 'PREVENTIVE'],
      plannedDate:      [fromIsoDate(this.data?.plannedDate) ?? startOfToday(), Validators.required],
      completedDate:    [fromIsoDate(this.data?.completedDate)],
      mileageAtService: [this.data?.mileageAtService ?? 0],
      totalCost:        [this.data?.totalCost ?? 0],
      sparePartIds:     [this.data?.sparePartIds ?? []],
      status:           [this.data?.status ?? 'PLANNED'],
      notes:            [this.data?.notes ?? ''],
      components:       [this.data?.components ?? []],
      mechanic:         [this.data?.mechanic ?? ''],
      failureDescription: [this.data?.failureDescription ?? ''],
      parts:            this.fb.array([])
    });

    const initialParts = this.data?.parts?.length
      ? this.data.parts
      : (this.data?.sparePartIds ?? []).map(id => ({ sparePartId: id, quantity: 1 }));
    initialParts.forEach(p => this.addPart(p.sparePartId, p.quantity));

    this.planService.getAll()
      .pipe(takeUntil(this.destroy$))
      .subscribe(plans => {
        const names = plans.filter(p => p.active).map(p => p.component);
        const existing = this.data?.components ?? [];
        this.componentOptions = Array.from(new Set([...names, ...existing]));
      });
    this.sparePartService.getAll()
      .pipe(takeUntil(this.destroy$))
      .subscribe(parts => this.spareParts = parts);

    if (this.data?.vehicleId) {
      this.vehicleSearchControl.setValue(this.data.vehicleId, { emitEvent: false });
    }

    this.vehicleSearchControl.valueChanges
      .pipe(takeUntil(this.destroy$))
      .subscribe(value => {
        if (!this.selectedVehicle || value !== this.vehicleLabel(this.selectedVehicle)) {
          this.selectedVehicle = null;
          this.form.get('vehicleId')?.setValue('');
        }
        this.filterVehicles(value);
      });

    this.loadVehicles();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  loadVehicles(): void {
    this.loadingVehicles = true;
    this.vehicleLoadError = '';

    this.vehicleService.getAll()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: vehicles => {
          this.vehicles = vehicles;
          this.filteredVehicles = vehicles;
          this.loadingVehicles = false;
          this.preselectVehicle();
          this.form.get('vehicleId')?.updateValueAndValidity();
        },
        error: () => {
          this.vehicles = [];
          this.filteredVehicles = [];
          this.loadingVehicles = false;
          this.vehicleLoadError = 'Error al cargar vehículos';
          this.form.get('vehicleId')?.updateValueAndValidity();
        }
      });
  }

  onVehicleSelected(vehicleId: string): void {
    const vehicle = this.vehicles.find(v => v.id === vehicleId) ?? null;
    this.selectedVehicle = vehicle;
    this.form.get('vehicleId')?.setValue(vehicle?.id ?? '');
    this.form.get('vehicleId')?.updateValueAndValidity();
    this.vehicleSearchControl.setValue(vehicle ? this.vehicleLabel(vehicle) : '', { emitEvent: false });
    this.filteredVehicles = this.vehicles;
  }

  vehicleLabel(vehicle: Vehicle): string {
    return `${vehicle.plate} - ${vehicle.brand} ${vehicle.model} (${vehicle.year})`;
  }

  private filterVehicles(value: string): void {
    const term = value.trim().toLowerCase();
    if (!term) {
      this.filteredVehicles = this.vehicles;
      return;
    }

    this.filteredVehicles = this.vehicles.filter(vehicle => {
      const searchable = [
        vehicle.plate,
        vehicle.brand,
        vehicle.model,
        vehicle.year.toString(),
        vehicle.status,
        vehicle.id
      ].join(' ').toLowerCase();

      return searchable.includes(term);
    });
  }

  private preselectVehicle(): void {
    if (!this.data?.vehicleId) {
      return;
    }

    const vehicle = this.vehicles.find(v => v.id === this.data!.vehicleId) ?? null;
    this.selectedVehicle = vehicle;
    if (vehicle) {
      this.vehicleSearchControl.setValue(this.vehicleLabel(vehicle), { emitEvent: false });
    }
  }

  private existingVehicleValidator(control: AbstractControl): ValidationErrors | null {
    const vehicleId = control.value as string;
    if (!vehicleId) {
      return null;
    }

    return this.vehicles.some(vehicle => vehicle.id === vehicleId) ? null : { unknownVehicle: true };
  }

  get partsArray(): FormArray {
    return this.form.get('parts') as FormArray;
  }

  get inventoryLocked(): boolean {
    return !!this.data?.inventoryApplied;
  }

  get partsCost(): number {
    return (this.partsArray.value as { sparePartId: string; quantity: number }[]).reduce((sum, p) => {
      const part = this.spareParts.find(sp => sp.id === p.sparePartId);
      return sum + (part ? part.unitCost * (Number(p.quantity) || 0) : 0);
    }, 0);
  }

  addPart(sparePartId = '', quantity = 1): void {
    this.partsArray.push(this.fb.group({
      sparePartId: [sparePartId, Validators.required],
      quantity: [quantity, [Validators.required, Validators.min(1)]]
    }));
  }

  removePart(index: number): void {
    this.partsArray.removeAt(index);
  }

  submit(): void {
    if (this.form.valid) {
      const raw = this.form.getRawValue();
      const parts = (raw.parts as { sparePartId: string; quantity: number }[])
        .filter(p => p.sparePartId)
        .map(p => ({ sparePartId: p.sparePartId, quantity: Number(p.quantity) }));
      const payload = {
        ...raw,
        parts,
        sparePartIds: parts.map(p => p.sparePartId),
        plannedDate: toIsoDate(raw.plannedDate),
        completedDate: raw.completedDate ? toIsoDate(raw.completedDate) : null,
        failureDescription: raw.type === 'CORRECTIVE' ? raw.failureDescription : ''
      };
      const value = this.isEdit
        ? { ...payload, id: this.data!.id, createdAt: this.data!.createdAt }
        : payload;
      this.dialogRef.close(value);
    }
  }

  cancel(): void {
    this.dialogRef.close(null);
  }
}
