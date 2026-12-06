package com.librosmario.pedidos.service;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.librosmario.pedidos.entity.Comercio;
import com.librosmario.pedidos.entity.CuentaProveedor;
import com.librosmario.pedidos.entity.Distribuidora;
import com.librosmario.pedidos.entity.Remito;
import com.librosmario.pedidos.entity.RemitoItem;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.exception.ResourceNotFoundException;
import com.librosmario.pedidos.entity.Catalogo;
import com.librosmario.pedidos.entity.RemitoItem;
import com.librosmario.pedidos.payload.ActualizacionCuentaProveedorDTO;
import com.librosmario.pedidos.payload.ActualizacionPrecioDTO;
import com.librosmario.pedidos.payload.ConsignacionEstadoCuentaDTO;
import com.librosmario.pedidos.payload.CuentaProveedorDeConsignacionDTO;
import com.librosmario.pedidos.payload.ResultadoPreciosDTO;
import com.librosmario.pedidos.entity.BorradorRemito;
import com.librosmario.pedidos.payload.BorradorDTO;
import com.librosmario.pedidos.repository.BorradorRemitoRepository;
import com.librosmario.pedidos.repository.CatalogoRepository;
import com.librosmario.pedidos.entity.Recibo;
import com.librosmario.pedidos.repository.ComercioRepository;
import com.librosmario.pedidos.repository.CuentaProveedorRepository;
import com.librosmario.pedidos.repository.ReciboRepository;
import com.librosmario.pedidos.repository.DistribuidoraRepository;
import com.librosmario.pedidos.repository.RemitoItemRepository;
import com.librosmario.pedidos.repository.RemitoRepository;
import com.librosmario.pedidos.repository.specifications.RemitoSpecifications;

@Service
public class RemitoService {

	private static final Logger logger = LogManager.getLogger(RemitoService.class);

	@Autowired
	RemitoRepository repository;

	@Autowired
	RemitoItemRepository remitoItemRepository;

	@Autowired
	DistribuidoraRepository distribuidoraRepository;

	@Autowired
	ComercioRepository comercioRepository;

	@Autowired
	ReciboRepository reciboRepository;

	@Autowired
	CatalogoRepository catalogoRepository;

	@Autowired
	BorradorRemitoRepository borradorRepository;

	@Autowired
	CuentaProveedorRepository cuentaProveedorRepository;

	public Remito createRemito(Remito remito) {
		normalizarDestinatario(remito);

		if (remito.getItems() != null) {
			for (RemitoItem item : remito.getItems()) {
				item.setRi_remito_re(remito);
				resolverCuentaProveedor(item);
			}
		}
		remito = repository.save(remito);
		logger.info("Remito created with id '{}' and {} items",
				remito.getRe_remito_k(),
				remito.getItems() != null ? remito.getItems().size() : 0);
		return remito;
	}

	public Remito updateRemito(Integer id, Remito remitoDetails) {
		Remito remito = repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Remito", "id", id));

		remito.setRe_fecha(remitoDetails.getRe_fecha());
		remito.setRe_observaciones(remitoDetails.getRe_observaciones());

		normalizarDestinatario(remitoDetails);
		remito.setRe_tipo(remitoDetails.getRe_tipo());
		remito.setRe_distribuidora_ed(remitoDetails.getRe_distribuidora_ed());
		remito.setRe_comercio_cm(remitoDetails.getRe_comercio_cm());

		// Remove old items
		if (remito.getItems() != null) {
			remitoItemRepository.deleteAll(remito.getItems());
			remito.getItems().clear();
		}

		// Add new items
		if (remitoDetails.getItems() != null) {
			for (RemitoItem item : remitoDetails.getItems()) {
				item.setRi_remito_re(remito);
				item.setRi_remito_item_k(null);
				resolverCuentaProveedor(item);
			}
			remito.setItems(new ArrayList<>(remitoDetails.getItems()));
		}

		remito = repository.save(remito);
		logger.info("Remito updated with id '{}'", id);
		return remito;
	}

	/**
	 * Sin @Transactional, findById devuelve el remito ya DETACHED (su propia transaccion de
	 * lectura ya cerro). repository.delete() sobre una entidad detached la mergea primero, y el
	 * merge de un remito cuyos items (cascade ALL) siguen en el objeto los reinserta -- deshaciendo
	 * el deleteAll de arriba y dejando el remito entero intacto aunque la llamada devuelva 204.
	 */
	@Transactional
	public void deleteRemito(Integer id) {
		Remito remito = repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Remito", "id", id));

		// Delete items first since cascade doesn't include REMOVE
		if (remito.getItems() != null) {
			remitoItemRepository.deleteAll(remito.getItems());
		}
		repository.delete(remito);
		logger.info("Remito deleted with id '{}'", id);
	}

	/**
	 * Deja el remito con un solo destinatario, el que corresponde a su tipo, y con las entidades
	 * traidas de la base. Sin el fetch, CascadeType.PERSIST intentaria INSERTar una fila que ya
	 * existe; sin el borrado del otro lado, un remito reetiquetado quedaria apuntando a los dos.
	 */
	private void normalizarDestinatario(Remito remito) {
		if (remito.getRe_tipo() == null) {
			remito.setRe_tipo(Remito.TIPO_DEVOLUCION);
		}

		if (Remito.esDeComercio(remito.getRe_tipo())) {
			remito.setRe_distribuidora_ed(null);
			if (remito.getRe_comercio_cm() != null && remito.getRe_comercio_cm().getId() > 0) {
				int comercioId = remito.getRe_comercio_cm().getId();
				Comercio managed = comercioRepository.findById(comercioId)
						.orElseThrow(() -> new ResourceNotFoundException("Comercio", "id", comercioId));
				remito.setRe_comercio_cm(managed);
			}
			return;
		}

		remito.setRe_comercio_cm(null);
		if (remito.getRe_distribuidora_ed() != null && remito.getRe_distribuidora_ed().getId() > 0) {
			int distribuidoraId = remito.getRe_distribuidora_ed().getId();
			Distribuidora managed = distribuidoraRepository.findById(distribuidoraId)
					.orElseThrow(() -> new ResourceNotFoundException("Distribuidora", "id", distribuidoraId));
			remito.setRe_distribuidora_ed(managed);
		}
	}

	/**
	 * Cuenta de proveedor opcional por item, solo tiene sentido en un remito de CONSIGNACION
	 * (entrega a un comercio): de que distribuidor es el libro que la libreria tiene en
	 * consignacion y a su vez consigna al comercio. Null para un libro de stock propio, que no se
	 * toca. Mismo motivo que normalizarDestinatario para traer la entidad manejada: sin esto,
	 * guardar el remito intentaria INSERTar una cuenta que ya existe.
	 */
	private void resolverCuentaProveedor(RemitoItem item) {
		if (item.getCuentaProveedor() == null || item.getCuentaProveedor().getId() == null) {
			item.setCuentaProveedor(null);
			return;
		}
		Integer cuentaProveedorId = item.getCuentaProveedor().getId();
		CuentaProveedor managed = cuentaProveedorRepository.findById(cuentaProveedorId)
				.orElseThrow(() -> new ResourceNotFoundException("CuentaProveedor", "id", cuentaProveedorId));
		item.setCuentaProveedor(managed);
		if (item.getMargenPct() == null) {
			item.setMargenPct(managed.getMargen());
		}
	}

	public Remito findById(Integer id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Remito", "id", id));
	}

	/**
	 * Deja el precio nuevo en los items de entrega de ese titulo, sin tocar ri_precio: el remito
	 * de entrega ya emitido tiene que seguir mostrando el precio con el que salio.
	 */
	@Transactional
	public void actualizarPrecio(ActualizacionPrecioDTO actualizacion) {
		if (actualizacion.getComercioId() == null) {
			throw new BadRequestException("Falta el comercio");
		}
		if (actualizacion.getPrecio() == null || actualizacion.getPrecio() < 0) {
			throw new BadRequestException("Precio invalido");
		}

		String clave = claveTitulo(actualizacion.getIsbn(), actualizacion.getNombreLibro());
		List<RemitoItem> items = remitoItemRepository.itemsDeConsignacion(actualizacion.getComercioId()).stream()
				.filter(i -> claveTitulo(i.getRi_isbn(), i.getRi_nombre_libro()).equals(clave))
				.collect(Collectors.toList());

		if (items.isEmpty()) {
			throw new ResourceNotFoundException("Titulo en consignacion", "titulo",
					actualizacion.getNombreLibro());
		}
		items.forEach(i -> i.setRi_precio_actual(actualizacion.getPrecio()));
		remitoItemRepository.saveAll(items);
		logger.info("Precio actualizado a '{}' en {} items del comercio '{}'",
				actualizacion.getPrecio(), items.size(), actualizacion.getComercioId());
	}

	/**
	 * Cuenta de proveedor nueva para un titulo que un comercio ya tiene en consignacion, sin
	 * reabrir el remito de entrega ya firmado -- igual que actualizarPrecio, pero para la cuenta.
	 * Resuelve el reclamo de los libros consignados antes de que existiera esta cuenta (o antes de
	 * saber de que cuenta eran): se corrige aca y, al liquidarse la venta, LiquidacionConsignacionService
	 * ya la encuentra en itemsDeConsignacion.
	 *
	 * Solo toca entregas pendientes (CONSIGNACION), nunca una venta ya liquidada: esa ya cerro sin
	 * cuenta y retocarla ahora facturaria algo que en su momento se vendio como stock propio.
	 */
	@Transactional
	public void actualizarCuentaProveedor(ActualizacionCuentaProveedorDTO actualizacion) {
		if (actualizacion.getComercioId() == null) {
			throw new BadRequestException("Falta el comercio");
		}

		String clave = claveTitulo(actualizacion.getIsbn(), actualizacion.getNombreLibro());
		List<RemitoItem> items = remitoItemRepository.itemsDeConsignacion(actualizacion.getComercioId()).stream()
				.filter(i -> claveTitulo(i.getRi_isbn(), i.getRi_nombre_libro()).equals(clave))
				.collect(Collectors.toList());

		if (items.isEmpty()) {
			throw new ResourceNotFoundException("Titulo en consignacion", "titulo",
					actualizacion.getNombreLibro());
		}

		if (actualizacion.getCuentaProveedorId() == null) {
			items.forEach(i -> {
				i.setCuentaProveedor(null);
				i.setMargenPct(null);
			});
		} else {
			CuentaProveedor cuenta = cuentaProveedorRepository.findById(actualizacion.getCuentaProveedorId())
					.orElseThrow(() -> new ResourceNotFoundException(
							"CuentaProveedor", "id", actualizacion.getCuentaProveedorId()));
			double margen = actualizacion.getMargenPct() != null ? actualizacion.getMargenPct() : cuenta.getMargen();
			items.forEach(i -> {
				i.setCuentaProveedor(cuenta);
				i.setMargenPct(margen);
			});
		}
		remitoItemRepository.saveAll(items);
		logger.info("Cuenta de proveedor actualizada en {} items del comercio '{}'",
				items.size(), actualizacion.getComercioId());
	}

	/**
	 * De que cuenta es, hoy, cada titulo que este comercio tiene en consignacion -- para que la
	 * pantalla de estado de cuenta pueda mostrar la cuenta ya elegida junto a cada fila. Si un
	 * mismo titulo se entrego mas de una vez con cuentas distintas, gana la entrega mas reciente
	 * (itemsDeConsignacion ya viene ordenada por fecha ASC, asi que la ultima pisa el mapa) --
	 * mismo criterio que LiquidacionConsignacionService usa al liquidar una venta.
	 */
	public List<CuentaProveedorDeConsignacionDTO> cuentasProveedorDeConsignacion(Integer comercioId) {
		Map<String, RemitoItem> porTitulo = new LinkedHashMap<>();
		for (RemitoItem item : remitoItemRepository.itemsDeConsignacion(comercioId)) {
			if (item.getCuentaProveedor() != null) {
				porTitulo.put(claveTitulo(item.getRi_isbn(), item.getRi_nombre_libro()), item);
			}
		}
		return porTitulo.values().stream()
				.map(i -> new CuentaProveedorDeConsignacionDTO(
						i.getRi_isbn(), i.getRi_nombre_libro(), i.getCuentaProveedor().getId(), i.getMargenPct()))
				.collect(Collectors.toList());
	}

	/**
	 * Trae los precios vigentes del catalogo para lo que el comercio tiene en consignacion.
	 *
	 * Solo alcanza a los titulos cuyo ISBN sigue coincidiendo: los entregados antes de la
	 * reimportacion del catalogo tienen el ISBN viejo y no matchean, y esos hay que corregirlos a
	 * mano. Por eso devuelve tambien cuantos quedaron sin coincidencia, en vez de decir que
	 * actualizo todo.
	 */
	@Transactional
	public ResultadoPreciosDTO actualizarPreciosDesdeCatalogo(Integer comercioId) {
		List<RemitoItem> items = remitoItemRepository.itemsDeConsignacion(comercioId);
		Set<String> actualizados = new HashSet<>();
		Set<String> sinCoincidencia = new HashSet<>();

		for (RemitoItem item : items) {
			String clave = claveTitulo(item.getRi_isbn(), item.getRi_nombre_libro());
			Double precio = precioDeCatalogo(item.getRi_isbn());
			if (precio == null) {
				sinCoincidencia.add(clave);
				continue;
			}
			item.setRi_precio_actual(precio);
			actualizados.add(clave);
		}
		remitoItemRepository.saveAll(items);
		// Un titulo puede tener varias entregas: se cuentan titulos, que es lo que se ve en pantalla.
		sinCoincidencia.removeAll(actualizados);
		logger.info("Precios del catalogo aplicados al comercio '{}': {} titulos, {} sin coincidencia",
				comercioId, actualizados.size(), sinCoincidencia.size());
		return new ResultadoPreciosDTO(actualizados.size(), sinCoincidencia.size());
	}

	private Double precioDeCatalogo(String isbn) {
		if (isbn == null || isbn.trim().isEmpty()) {
			return null;
		}
		return catalogoRepository.findByIsbn(isbn.trim()).stream()
				.map(Catalogo::getPrecio)
				.filter(p -> p != null && p > 0)
				.max(Double::compare)
				.orElse(null);
	}

	// --- Borrador del remito en curso ---

	/**
	 * Guarda lo que se lleva cargado. Es un upsert por usuario y tipo: cada operador tiene un
	 * borrador por pantalla y el ultimo guardado pisa al anterior, que es exactamente lo que se
	 * quiere de un autoguardado.
	 */
	@Transactional
	public void guardarBorrador(BorradorDTO borrador) {
		String usuario = usuarioActual();
		if (usuario == null) {
			throw new BadRequestException("No hay usuario para guardar el borrador");
		}
		BorradorRemito registro = borradorRepository
				.findByUsuarioYTipo(usuario, borrador.getTipo())
				.orElseGet(BorradorRemito::new);
		registro.setBr_usuario(usuario);
		registro.setBr_tipo(borrador.getTipo());
		registro.setBr_contenido(borrador.getContenido());
		registro.setBr_fecha(new Date());
		borradorRepository.save(registro);
	}

	/** Devuelve null si el usuario no tiene nada a medio cargar de ese tipo. */
	public BorradorDTO obtenerBorrador(String tipo) {
		return borradorRepository.findByUsuarioYTipo(usuarioActual(), tipo)
				.map(b -> new BorradorDTO(b.getBr_tipo(), b.getBr_contenido()))
				.orElse(null);
	}

	@Transactional
	public void borrarBorrador(String tipo) {
		borradorRepository.findByUsuarioYTipo(usuarioActual(), tipo)
				.ifPresent(borradorRepository::delete);
	}

	/** El borrador es de quien lo carga: el de un operador no le aparece a otro. */
	private String usuarioActual() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		return auth == null ? null : auth.getName();
	}

	/** Misma clave que usa la liquidacion: ISBN y titulo, recortados y en minusculas. */
	private String claveTitulo(String isbn, String nombreLibro) {
		return normalizar(isbn) + "|" + normalizar(nombreLibro);
	}

	private String normalizar(String valor) {
		return valor == null ? "" : valor.trim().toLowerCase();
	}

	/** El mismo detalle que se imprime, en .xlsx, para que el negocio lo cruce con sus existencias. */
	public byte[] generarReporteConsignacion(Integer comercioId, String fechaDesde, String fechaHasta) {
		Comercio comercio = comercioRepository.findById(comercioId)
				.orElseThrow(() -> new ResourceNotFoundException("Comercio", "id", comercioId));
		return ConsignacionReporteExcel.build(comercio,
				estadoCuentaConsignacion(comercioId, fechaDesde, fechaHasta));
	}

	public Recibo findReciboByRemito(Integer remitoId) {
		return reciboRepository.findByRemitoId(remitoId)
				.orElseThrow(() -> new ResourceNotFoundException("Recibo", "remito", remitoId));
	}

	public List<Remito> findByAll(String distribuidora, String observaciones, String fechaDesde, String fechaHasta) {
		return findByAll(distribuidora, observaciones, fechaDesde, fechaHasta, null);
	}

	public List<Remito> findByAll(String distribuidora, String observaciones, String fechaDesde, String fechaHasta,
			String tipo) {
		Specification<Remito> specification = Specification
				.where(distribuidora == null ? null : RemitoSpecifications.destinatarioContains(distribuidora))
				.and(observaciones == null ? null : RemitoSpecifications.observacionesContains(observaciones));
		specification = addTipo(specification, tipo);
		specification = addDates(specification, fechaDesde, fechaHasta);
		return repository.findAll(specification);
	}

	public List<Remito> findByAny(String parametro, String fechaDesde, String fechaHasta) {
		return findByAny(parametro, fechaDesde, fechaHasta, null);
	}

	public List<Remito> findByAny(String parametro, String fechaDesde, String fechaHasta, String tipo) {
		Specification<Remito> specification = Specification
				.where(RemitoSpecifications.destinatarioContains(parametro)
						.or(RemitoSpecifications.observacionesContains(parametro))
						.or(RemitoSpecifications.itemLibroContains(parametro)));
		specification = addTipo(specification, tipo);
		specification = addDates(specification, fechaDesde, fechaHasta);
		return repository.findAll(specification);
	}

	/**
	 * Todas las ventas de consignacion impagas, de cualquier comercio y sin limite de fecha: la
	 * consulta de remitos siempre pide un periodo, asi que una venta vieja sin cobrar queda
	 * invisible hasta que alguien ensancha el rango a mano. Esta no tiene ese filtro.
	 */
	public List<Remito> findVentasSinPagar() {
		return repository.findAll(RemitoSpecifications.ventaSinPagar());
	}

	/**
	 * Que hay hoy en la calle: por comercio y por libro, lo entregado en consignacion.
	 * Sin registro de ventas ni devoluciones, lo entregado ES el saldo pendiente.
	 */
	public List<ConsignacionEstadoCuentaDTO> estadoCuentaConsignacion(Integer comercioId, String fechaDesde,
			String fechaHasta) {
		return estadoCuentaConsignacion(comercioId, null, fechaDesde, fechaHasta);
	}

	public List<ConsignacionEstadoCuentaDTO> estadoCuentaConsignacion(Integer comercioId, String libro,
			String fechaDesde, String fechaHasta) {
		SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
		Date desde = null;
		Date hasta = null;
		try {
			if (fechaDesde != null && !fechaDesde.isEmpty()) {
				desde = sdf.parse(fechaDesde);
			}
			if (fechaHasta != null && !fechaHasta.isEmpty()) {
				hasta = sdf.parse(fechaHasta);
			}
		} catch (ParseException e) {
			logger.error("Error parsing date", e);
		}
		String termino = libro == null || libro.trim().isEmpty() ? null : libro.trim();
		return remitoItemRepository.estadoCuentaConsignacion(comercioId, termino, desde, hasta);
	}

	/** {@code tipo} admite varios separados por coma, p.ej. "CONSIGNACION,RETIRO". */
	private Specification<Remito> addTipo(Specification<Remito> specification, String tipo) {
		if (tipo == null || tipo.isEmpty()) {
			return specification;
		}
		List<String> tipos = Arrays.stream(tipo.split(","))
				.map(String::trim)
				.filter(t -> !t.isEmpty())
				.collect(Collectors.toList());
		if (tipos.isEmpty()) {
			return specification;
		}
		return specification.and(RemitoSpecifications.tipoIn(tipos));
	}

	private Specification<Remito> addDates(Specification<Remito> specification, String fechaDesde, String fechaHasta) {
		SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
		try {
			if (fechaDesde != null) {
				specification = specification.and(RemitoSpecifications.fechaGreaterOrEquals(sdf.parse(fechaDesde)));
			}
			if (fechaHasta != null) {
				specification = specification.and(RemitoSpecifications.fechaLessOrEquals(sdf.parse(fechaHasta)));
			}
		} catch (ParseException e) {
			logger.error("Error parsing date", e);
		}
		return specification;
	}

}
