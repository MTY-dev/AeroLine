# AeroLine: UML and Rubric Traceability

Status values: **Correct**, **Partially implemented**, **Missing**, **Incorrect**, **Verified**.
**Verified** means the behaviour and the call path were checked by an automated test that ran against the database built from the project's own SQL scripts (see section 7). Nothing is marked Verified only because a class or method exists.

Sources: class diagram (page 1 of `25i0710_25i0599_J.pdf` and `SDA Class Diagram.svg`), SD1-SD12 (pages 2-13), the expanded use cases (`Use-Cases Document.docx`, used as the SSDs), and `AeroLine DataBase.zip`.

---

## 1. Interpretation of three inconsistencies inside the diagrams

The diagrams are final and cannot be changed, so the code follows the only reading that makes the diagram set consistent with itself.

| Diagram element | Problem | Code |
|---|---|---|
| Class diagram: second `ReportController` box (`-persistence`, `+compile`, `+validateCriteria`) | Same name as the real `ReportController`, whose attribute is `generator : ReportGenerator` | `controller/ReportGenerator.java`; SD12 sends `compile` and `validateCriteria` to `:ReportGenerator` |
| `Wallet.transactions : List<Reservation>` | `deduct`/`credit` return `Transaction`; a wallet's history is transactions | `List<Transaction>` |
| SD8 second lifeline `userUI : UserManagementUI` receives `addAccount` | The class diagram puts `addAccount` on `UserManagementController` | `UserManagementUI` → `UserManagementController.addAccount` |

## 2. Justified type and signature mappings (applies to several rows below)

| Diagram | Code | Reason |
|---|---|---|
| `userId`, `reservationId`, `walletId`, `transactionId : int` | `String` | The database keys are `VARCHAR` (`PAS-000001`, `RES-000001`); login IDs and seed data depend on them |
| `User.getRole() : String` | `getRole() : String` (kept) plus `getUserRole() : UserRole` | The diagram signature is kept; the enum is used for access checks |
| `User.password` | Stores the PBKDF2 hash | Passwords are never stored in plain text |
| `Seat.isAvailable() : Boolean` | `Boolean` | As in the diagram |
| `Flight.getAvailableSeats() : List` | `List<Seat>`; the seat count is `getAvailableSeatCount()` | The attribute `availableSeats : int` and the method would otherwise clash |
| `PersistenceHandler.findById(id) : T` | Returns `null` when not found | As in the diagram (no `Optional`) |
| `PromoCode.strategy : DiscountStrategy` | Attribute set from `discountType` by `DiscountStrategy.forType` | Factory method keeps type and strategy in step |
| `ReportExporter.export(r) : File` | `export(r) : File`; the target file is given to the exporter's constructor | The diagram signature is kept |
| Method parameters used by the UI | Extra parameter added where a rule needs it: `makePayment(r, pin)`, `modifyReservation(..., pin)`, `addAccount(..., details, password, pin)`, `queryReportData(type, from, to, airlineId)`, `trackFlightStatus(no, date)` overload | Wallet PIN (payment security), role-specific account fields required by the tables, a manager only sees his or her airline, a flight number repeats on different dates |
| SQL constants in the persistence boxes | Same constant names, real column names | The diagram writes `wallets.user_id`, `reservations.user_id`, `departure_date_time`; the schema has `wallet_id`, `passenger_id`, `departure_datetime` |

---

## 3. Class Diagram mapping

| UML class | Code | Status | Correction made | Verification |
|---|---|---|---|---|
| User | `model/User.java` (abstract) | Verified | Abstract class; `login(email, password)`, `isActive()`, abstract `getRole(): String`; attributes as in the diagram | `DomainModelTest.usersLogInAndAnswerTheirRole`, `SequenceDiagramIT.rolesAndLogin` |
| Passenger | `model/Passenger.java` | Verified | `wallet`, `reservations`, `createReservation(f, s)` (creates the Reservation, reserves the Seat), `hasActiveReservationOn(f)` | `DomainModelTest.passengerCreatesPendingReservationAndReservesSeat`, `SequenceDiagramIT.sd3…` |
| Admin | `model/Admin.java` | Verified | Overrides `getRole()` | `DomainModelTest.usersLogInAndAnswerTheirRole` |
| FlightOperationManager | `model/FlightOperationManager.java` | Verified | `airline : Airline`, overrides `getRole()`, `manages(flight)` | `SequenceDiagramIT.sd9…` (ownership) |
| Airline | `model/Airline.java` | Verified | Class with `airlineId, name, code` | used by every flight load |
| Airport | `model/Airport.java` | Verified | Class with `airportCode, name, city, country` | `SequenceDiagramIT.sd10ViewReservations` (flight knows its airports) |
| Flight | `model/Flight.java` | Verified | Class; `departureAirport/arrivalAirport : Airport`, `seats : List<Seat>`, `isBookable`, `getAvailableSeats`, `findSeat`, `changeStatus → FlightHistory`, `reschedule → FlightHistory`; creates its seats (SD9) | `DomainModelTest.flightCreatesItsSeatsWithCabinLayout`, `…StatusChangesFollowTheAllowedMoves`, `…rescheduleKeepsStatus…` |
| Seat | `model/Seat.java` | Verified | Class; `isAvailable`, `reserve`, `release` | SD3/SD4/SD5 tests check `seats.status` in the database |
| FlightHistory | `model/FlightHistory.java` | Verified | Created by `Flight.changeStatus` / `reschedule` | `SequenceDiagramIT.sd9…` (`rescheduleFlight logged`) |
| Reservation | `model/Reservation.java` | Verified | Holds `passenger, flight, seat, promoCode`; `confirm, cancel, applyPromo, calculateFinalAmount, isPaymentExpired, isEligibleForChange, change`, plus SD5's `isEligibleForCancellation` and SD4's `calculateFareDifference` | `DomainModelTest` (5 tests), SD3-SD7 integration tests |
| ReservationChange | `model/ReservationChange.java` | Verified | `oldFlight, newFlight, oldSeat, newSeat`, created by `Reservation.change` | `SequenceDiagramIT.sd4…` (change history) |
| Transaction | `model/Transaction.java` | Verified | Created by `Wallet.deduct` / `credit` | `SequenceDiagramIT.sd3…` (`<<create>> Transaction(Payment, totalAmount)`) |
| Wallet | `model/Wallet.java` | Verified | `transactions`, `hasSufficientBalance`, `deduct(amount, r): Transaction`, `credit(amount, r): Transaction` | `DomainModelTest.walletCreatesTransactionsAndRejectsOverdraft` |
| PromoCode | `model/PromoCode.java` | Verified | `strategy`, `isValid(f, today)`, `hasReachedLimit`, `calculateDiscount`, `incrementUsage` | `DomainModelTest.promoCodeUsesItsStrategy…`, `SequenceDiagramIT.sd3…` (SD6 part) |
| DiscountStrategy / FixedDiscount / PercentageDiscount | `model/…` | Verified | Strategy interface and two strategies | `DomainModelTest.promoCodeUsesItsStrategy…` |
| Report | `model/Report.java` | Verified | `reportId, reportType, dateFrom, dateTo, generatedDate, exportFormat, rows`; saved in new `reports` table | `SequenceDiagramIT.sd12GenerateReports` |
| FlightController | `controller/FlightController.java` (was `SearchController`) | Verified | `searchFlights`, `compareFlights`, `trackFlightStatus`, private `validateCriteria` | SD1, SD2, SD11 tests + `UiFlowIT` |
| ReservationController | `controller/ReservationController.java` | Verified | SD3/4/5/6/10 methods (`makeReservation, modifyReservation, cancelReservation, viewReservations, applyPromoCode` + the SD helper messages) | SD3-SD6, SD10 tests + `UiFlowIT` |
| PaymentController | `controller/PaymentController.java` | Verified | `makePayment(r): Transaction`, `refund(r, amount): Transaction` | SD5, SD7, SD9 (airline cancellation refund) tests |
| UserManagementController | `controller/UserManagementController.java` | Verified | `addAccount(u)`, `addAccount(name, email, phoneNumber, role, …)` (SD8), `updateAccount(u)`, `deleteAccount(id)` | `SequenceDiagramIT.sd8ManageUsers`, `UiFlowIT.adminManagesUsers` |
| FlightManagementController | `controller/FlightManagementController.java` | Verified | Fields `notifier`, `paymentController`; `createFlight(f)`, `createFlight(details)` (SD9), `updateFlight(f)`, `rescheduleFlight(f, dep, arr)`, `cancelFlight(f)` | `SequenceDiagramIT.sd9…` |
| NotificationService | `services/NotificationService.java` | Verified | `notifyPassenger(p, message)`, `notifyPassengers(ps, message)` | `sd9` (reschedule and cancel notify), notifications screen |
| ReportController | `controller/ReportController.java` | Verified | `generator : ReportGenerator`, `generateReport(type, from, to): Report`, `exportReport(r, exporter): File` | `SequenceDiagramIT.sd12…`, `UiFlowIT.managerCreatesFlightAndGeneratesReport` |
| ReportGenerator (see §1) | `controller/ReportGenerator.java` | Verified | `persistence`, `compile(type, from, to)`, `validateCriteria(from, to)` | `SequenceDiagramIT.sd12…` |
| ReportExporter / PdfExporter / CsvExporter | `services/ReportExporter.java`, `PdfExporter.java`, `CsvExporter.java` (+ `HtmlExporter`, extra) | Verified | Interface and implementations; PDF written without a library | `sd12` exports all formats and checks the PDF structure |
| PersistenceHandler<T, ID> | `persistence/PersistenceHandler.java` | Verified | `save, update, delete, findById, findAll` | implemented by every handler below |
| PersistenceException | `persistence/PersistenceException.java` | Verified | `PersistenceException(message, cause)` | `SequenceDiagramIT.databaseFailureBecomesPersistenceException` |
| DataBaseConnection | `persistence/DataBaseConnection.java` | Verified | Singleton: `getInstance, connect, close, beginTransaction, commit, rollback, executeUpdate, executeQuery`; one connection per thread | every integration test; rollback test |
| UserPersistenceHandler | `persistence/UserPersistenceHandler.java` | Verified | `findByEmail`, `existsByEmailOrPhone`, `findByRole`; saves the subtype row (polymorphic) | `sd8` |
| AirportPersistenceHandler | `…/AirportPersistenceHandler.java` | Correct | `findByCity` + CRUD (`findByCity` is available but no screen needs a city search) | `findAll`/`findById` used by SD9 and search |
| WalletPersistenceHandler | `…/WalletPersistenceHandler.java` | Verified | `findByUserId`, `updateBalance` (+ locking variant) | SD4, SD5, SD7 |
| FlightPersistenceHandler | `…/FlightPersistenceHandler.java` | Verified | `search`, `findByNumber`, `updateAvailableSeats`, `updateStatus`; `save(flight)` saves the seats too | SD1, SD9, SD11 |
| TransactionPersistenceHandler | `…/TransactionPersistenceHandler.java` | Verified | `findByWallet`, `findByReservation` | SD7, SD5 |
| AirlinePersistenceHandler | `…/AirlinePersistenceHandler.java` | Verified | `findByCode` + CRUD | account forms, complaints |
| SeatPersistenceHandler | `…/SeatPersistenceHandler.java` | Verified | `findByFlight`, `findAvailableByFlight`, `updateStatus`, `saveAll` | SD3-SD5, SD9 |
| FlightHistoryPersistenceHandler | `…/FlightHistoryPersistenceHandler.java` | Verified | `findByFlight` | SD9, SD11 |
| PromoCodePersistenceHandler | `…/PromoCodePersistenceHandler.java` | Verified | `findByCode`, `incrementTimesUsed` | SD6 |
| ReservationPersistenceHandler | `…/ReservationPersistenceHandler.java` | Verified | `findByPassenger`, `findByFlight`, `findExpiredPending`, `hasPassengerUsedPromo`; the diagram's `updateStatus(id, status)` is `update(r)`, which writes status, payment deadline, cancellation date and fee together | SD3-SD7, SD10, sweeper test |
| ReservationChangePersistenceHandler | `…/ReservationChangePersistenceHandler.java` | Verified | `findByReservation` | SD4 |
| ReportPersistenceHandler | `…/ReportPersistenceHandler.java` | Verified | `findByGeneratedBy`, `queryReportData` | SD12 |

**Classes not in the class diagram, kept because features depend on them (documented extensions):** `ApplicationController` (start/stop), `AuthController`, `WalletController`, `WaitlistController`, `DisruptionController`, `ComplaintController`, `DiscountController`, `NotificationController`; value records `TravelerDetails`, `FlightDetails`, `FlightOffer`, `ScoredFlight`, `DayFare`, `FlightSearchCriteria`, `AccountData`, `WaitlistEntry`, `DisruptionOffer`, `Complaint`, `Notification`, `FlatDiscount`; `CancellationPolicy` (fee rules used by `Reservation`); `services.UserFactory`, `PricingService`, `SeatHoldService`, `BoardingPassService`, `QrCodeGenerator`, `PromoCodeGenerator`, `HtmlExporter`; handlers for complaints, waitlist, disruption offers, notifications, flat discounts and ID counters.

---

## 4. Sequence Diagram mapping

The "Actual caller" is the JavaFX screen class named after the SD's UI lifeline. Every row was checked with grep (UI → controller call exists) and by a test.

### SD1 Search Flight: `SearchFlightUI → FlightController → FlightPersistenceHandler → Flight`
| # | UML message | Source method | Actual caller | Status |
|---|---|---|---|---|
| 1.1 | displaySearchForm() | `SearchFlightUI.displaySearchForm` | sidebar "Search flights" | Verified |
| 2.1 | searchFlights(from, to, date) | `FlightController.searchFlights(String,String,LocalDate)` | `SearchFlightUI.searchFlight` (via the filter/sort overload) | Verified |
| 2.1.1 | validateCriteria | `FlightController.validateCriteria` (private) | `searchFlights` | Verified |
| 2.1.2 | search(from, to, date) | `FlightPersistenceHandler.search` | `searchFlights` | Verified |
| 2.1.4 | loop isBookable() | `Flight.isBookable` | loop in `searchFlights` | Verified |
| 2.1.6/7/8 | displayMatchingFlights / displayNoFlightsFound / displayInvalidCriteria | `SearchFlightUI` methods | `searchFlight` | Verified |
| 3.1 | getFlightDetails(flightNumber, date) | `FlightController.getFlightDetails` | `SearchFlightUI.selectFlight` | Verified |
| 3.1.1 | findByNumber(flightNumber, date) | `FlightPersistenceHandler.findByNumber` | `getFlightDetails` | Verified |
| 3.1.3 | displayDetails(flight, options) | `SearchFlightUI.displayDetails` | `selectFlight` | Verified |

### SD2 Compare Flights: `CompareFlightUI → FlightController → FlightPersistenceHandler → Flight`
| # | UML message | Source method | Actual caller | Status |
|---|---|---|---|---|
| 1.1 | compareFlights(flightIds) | `FlightController.compareFlights(List)` (+ weighted overload) | `CompareFlightUI.selectFlightsToCompare` | Verified |
| 1.1.1 | validateSelection() | `FlightController.validateSelection` | `compareFlights` | Verified |
| 1.1.2/1.1.4 | loop findById, isBookable | `FlightPersistenceHandler.findById`, `Flight.isBookable` | `compareFlights` | Verified |
| 1.1.6/1.1.7 | displayComparedResults / displaySelectionError | `CompareFlightUI` methods | `selectFlightsToCompare` | Verified |
| 2.1 | getFlightDetails | `FlightController.getFlightDetails` | `CompareFlightUI.selectPreferredFlight` | Verified |

### SD3 Make Reservation: `ReservationUI → ReservationController → Passenger → Flight → Seat`
| # | UML message | Source method | Actual caller | Status |
|---|---|---|---|---|
| 1.1 | getAvailableSeats(flight) | `ReservationController.getAvailableSeats` | `ReservationUI.selectReservedFlight` | Verified |
| 1.1.1/1.1.3 | isBookable, getAvailableSeats | `Flight` | controller | Verified |
| 1.1.5/1.1.6 | displaySeatDetails / displayFlightUnavailable | `ReservationUI` | `selectReservedFlight` | Verified |
| 2.1 | selectSeat(flight, seatNumber) | `ReservationController.selectSeat` (also holds the seat 10 min, extra) | `ReservationUI.selectSeat` | Verified |
| 2.1.1/2.1.3/2.1.5 | findSeat, isAvailable, hasActiveReservationOn | `Flight.findSeat`, `Seat.isAvailable(For)`, `Passenger.hasActiveReservationOn` | controller | Verified |
| 2.1.7/2.1.8 | displayReservationSummary / displayError | `ReservationUI` | `selectSeat` | Verified |
| 3.1 | makeReservation(currentPassenger, flight, seat) | `ReservationController.makeReservation` | `ReservationUI.confirmReservation` | Verified |
| 3.1.1 | createReservation(flight, seat) | `Passenger.createReservation` | controller | Verified |
| 3.1.1.1 | <<create>> Reservation(flight, seat, Pending) | `Reservation` constructor | `Passenger.createReservation` | Verified |
| 3.1.1.2 | reserve() | `Seat.reserve` | `Passenger.createReservation` | Verified |
| 3.1.3 | displayPendingReservation | `ReservationUI` | `confirmReservation` | Verified |
| 4.1 / 4.1.1 | getPaymentAmount / calculateFinalAmount | `ReservationController.getPaymentAmount`, `Reservation.calculateFinalAmount` | `ReservationUI.proceedToPayment` | Verified |
| 4.1.3 | displayPaymentAmount | `ReservationUI` → opens `PaymentUI` (SD7) | `proceedToPayment` | Verified |

### SD4 Modify Reservation: `ReservationUI → ReservationController → Reservation → Flight → Seat → Wallet`
| # | UML message | Source method | Actual caller | Status |
|---|---|---|---|---|
| 1.1 + loop 1.1.1 | viewReservations, isEligibleForChange | `ReservationController.getModifiableReservations` → `viewReservations`, `Reservation.isEligibleForChange` | `ReservationUI.selectModifyReservation` | Verified |
| 1.1.3 | displayEligibleReservations | `ReservationUI` | | Verified |
| 2.1 | getReservationDetails | `ReservationController.getReservationDetails` | `ReservationUI.selectReservation` | Verified |
| 3.1 / 3.1.1 | getChangeOptions / getAvailableSeats | `ReservationController.getChangeOptions`, `Flight.getAvailableSeats` | `ReservationUI.selectModification` | Verified |
| 4.1 | checkChange(reservation, changeType, flight, seat) | `ReservationController.checkChange` | `ReservationUI.selectNewFlight` | Verified |
| 4.1.1/4.1.3/4.1.5 | isAvailable, calculateFareDifference, hasSufficientBalance | `Seat`, `Reservation`, `Wallet` | controller | Verified |
| 4.1.7/4.1.8 | displayFareDifference / displayError | `ReservationUI` | | Verified |
| 5.1 | modifyReservation | `ReservationController.modifyReservation` (+PIN) | `ReservationUI.confirmModification` | Verified |
| 5.1.1 (5.1.1.1, 5.1.1.2) | change → release (old), reserve (new) | `Reservation.change` → `Seat.release`, `Seat.reserve` | controller | Verified |
| 5.1.3 / 5.1.4 | deduct / credit | `Wallet.deduct`, `Wallet.credit` | controller | Verified |
| 5.1.5 | displayConfirmation | `ReservationUI` | | Verified |

### SD5 Cancel Reservation: `ReservationUI → ReservationController → Reservation → Seat → PaymentController → Wallet`
| # | UML message | Source method | Actual caller | Status |
|---|---|---|---|---|
| 1.1 + loop 1.1.1 | viewReservations, isEligibleForCancellation | `getCancellableReservations`, `Reservation.isEligibleForCancellation` | `ReservationUI.selectCancelReservation` | Verified |
| 2.1 / 2.1.1 | getCancellationDetails / calculateFinalAmount | `ReservationController.getCancellationDetails` | `ReservationUI.selectReservation` | Verified |
| 2.1.3 | displayCancellationDetails(refundAmount) | `ReservationUI` | | Verified |
| 3.1 | cancelReservation | `ReservationController.cancelReservation` | `ReservationUI.confirmCancellation` | Verified |
| 3.1.1 / 3.1.1.1 | cancel / release | `Reservation.cancel` → `Seat.release` | controller | Verified |
| opt 3.1.3 / 3.1.3.1 | refund / credit | `PaymentController.refund` → `Wallet.credit` | controller | Verified |
| 3.1.5 | displayConfirmation | `ReservationUI` | | Verified |

### SD6 Apply Promo Code: `PromoCodeUI → ReservationController → PromoCodePersistenceHandler → PromoCode → Reservation → ReservationPersistenceHandler`
| # | UML message | Source method | Actual caller | Status |
|---|---|---|---|---|
| 1.1 | requestCode | `PromoCodeUI.requestCode` | `selectApplyPromoCode` | Verified |
| 2.1 | validatePromoCode(reservation, code) | `ReservationController.validatePromoCode` | `PromoCodeUI.enterCode` | Verified |
| 2.1.1/2.1.3/2.1.5/2.1.7/2.1.9 | findByCode, isValid, hasReachedLimit, hasPassengerUsedPromo, calculateDiscount | handlers and `PromoCode` | controller | Verified |
| 2.1.11/2.1.12/2.1.13 | displayNewTotal / displayError | `PromoCodeUI` | | Verified |
| 3.1 | applyPromoCode(reservation, code) | `ReservationController.applyPromoCode` | `PromoCodeUI.confirmPromoCode` | Verified |
| 3.1.1 (3.1.1.1, 3.1.1.3) | applyPromo → calculateDiscount, calculateFinalAmount | `Reservation.applyPromo` | controller | Verified |
| 3.1.3 | incrementUsage | `PromoCode.incrementUsage` + `incrementTimesUsed` | controller | Verified |
| 3.1.4 | displayUpdatedSummary | `PromoCodeUI` | | Verified |

### SD7 Make Payment: `PaymentUI → PaymentController → Reservation → Wallet`
| # | UML message | Source method | Actual caller | Status |
|---|---|---|---|---|
| 1.1 (1.1.1, 1.1.3) | getPaymentSummary → calculateFinalAmount, getBalance | `PaymentController.getPaymentSummary` | `PaymentUI.selectMakePayment` | Verified |
| 1.1.5 | displayPaymentSummary | `PaymentUI` | | Verified |
| 2.1 | makePayment(reservation) | `PaymentController.makePayment` (+PIN) | `PaymentUI.confirmPayment` | Verified |
| 2.1.1 / 2.1.3 | isPaymentExpired / hasSufficientBalance | `Reservation`, `Wallet` | controller | Verified |
| 2.1.5 / 2.1.5.1 | deduct / <<create>> Transaction(Payment, totalAmount) | `Wallet.deduct` | controller | Verified |
| 2.1.7 | confirm | `Reservation.confirm` | controller | Verified |
| 2.1.8/2.1.9/2.1.10 | displayPaymentConfirmation / displayInsufficientBalance / displayPaymentNotPossible | `PaymentUI` (typed exceptions decide the branch) | | Verified |

### SD8 Manage Users: `UserManagementUI → UserManagementController → UserPersistenceHandler` (see §1)
| # | UML message | Source method | Actual caller | Status |
|---|---|---|---|---|
| 1.1 / 2.1 | displayManagementOptions / displayUserForm | `UserManagementUI` | sidebar, "Add user" | Verified |
| 3.1 | addAccount(name, email, phoneNumber, role) | `UserManagementController.addAccount` | `UserManagementUI.enterUserDetails` | Verified |
| 3.1.1 / 3.1.2 | validateDetails / existsByEmailOrPhone | controller / `UserPersistenceHandler` | controller | Verified |
| 3.1.4 | <<create>> User(..., Active) | `UserFactory.create` → Passenger / FlightOperationManager / Admin | controller | Verified |
| 3.1.5 | save(user) | `UserPersistenceHandler.save` (+ wallet for a passenger) | `addAccount(u, pin)` | Verified |
| 3.1.6 / 3.1.7 | displayUserCreationConfirmation / displayError | `UserManagementUI` | | Verified |

### SD9 Manage Flights: `FlightManagementUI → FlightManagementController → FlightPersistenceHandler`
| # | UML message | Source method | Actual caller | Status |
|---|---|---|---|---|
| 1.1 / 2.1 | displayFlightOperations / displayFlightForm | `FlightManagementUI` | sidebar, "Create flight" | Verified |
| 3.1 | createFlight(details) | `FlightManagementController.createFlight(FlightDetails)` | `FlightManagementUI.enterFlightDetails` | Verified |
| 3.1.1 / 3.1.2 | validateDetails / findByNumber(flightNumber, departureDate) | controller / handler | controller | Verified |
| 3.1.4 / loop 3.1.4.1 | <<create>> Flight(details, Scheduled) / <<create>> Seat(seatNumber, Available) | `Flight` constructor creates its seats | controller | Verified |
| 3.1.5 | save(flight) | `FlightPersistenceHandler.save` (flight + seats) | `createFlight(f)` | Verified |
| 3.1.6 / 3.1.7 | displayFlightCreationDetails / displayError | `FlightManagementUI` | | Verified |

### SD10 View Reservations: `ReservationViewUI → ReservationController → ReservationPersistenceHandler`
| # | UML message | Source method | Actual caller | Status |
|---|---|---|---|---|
| 1.1 / 1.1.1 | viewReservations / findByPassenger | `ReservationController.viewReservations` | `ReservationViewUI.selectViewReservations` | Verified |
| 1.1.3 / 1.1.4 | displayReservationList / displayNoReservations | `ReservationViewUI` | | Verified |
| 2.1 / 2.1.1 | getReservationDetails / findById | controller / handler | `ReservationViewUI.selectReservation` | Verified |
| 2.1.3 | displayReservationDetails | `ReservationViewUI` | | Verified |

### SD11 Track Flight Status: `FlightStatusUI → FlightController → FlightPersistenceHandler`
| # | UML message | Source method | Actual caller | Status |
|---|---|---|---|---|
| 1.1 | requestFlightNumber | `FlightStatusUI.requestFlightNumber` | sidebar | Verified |
| 2.1 | trackFlightStatus(flightNumber) | `FlightController.trackFlightStatus` (date overload) | `FlightStatusUI.enterFlightNumber` | Verified |
| 2.1.1 / 2.1.2 | validateInput / findByNumber | controller / handler | controller | Verified |
| 2.1.4/2.1.5/2.1.6 | displayFlightStatus / displayFlightNotFound / displayInvalidInput | `FlightStatusUI` | | Verified |

### SD12 Generate Reports: `ReportUI → ReportController → ReportGenerator → ReportPersistenceHandler → ReportExporter`
| # | UML message | Source method | Actual caller | Status |
|---|---|---|---|---|
| 1.1 / 2.1 | displayReportTypes / requestReportCriteria | `ReportUI` | sidebar, type choice | Verified |
| 3.1 | generateReport(reportType, from, to) | `ReportController.generateReport` | `ReportUI.enterReportCriteria` | Verified |
| 3.1.1 | validateCriteria(from, to) | `ReportGenerator.validateCriteria` | controller | Verified |
| 3.1.3 (3.1.3.1, 3.1.3.3) | compile → queryReportData, <<create>> Report(reportType, rows) | `ReportGenerator.compile`, `ReportPersistenceHandler.queryReportData`, `Report` | controller | Verified |
| 3.1.5/3.1.6/3.1.7 | displayReport / displayNoDataFound / displayInvalidCriteria | `ReportUI` | | Verified |
| 4.1 / 4.1.1 | exportReport(report, exporter) / export(report) | `ReportController.exportReport`, `ReportExporter.export` | `ReportUI.selectExportFormat` → `exportTo` | Verified |
| 4.1.3 | displayExportConfirmation | `ReportUI` | | Verified |

**Behaviour beyond the diagrams (kept, not drawn):** 10-minute seat hold, wallet PIN, traveler details, flat discounts, search filters and sorting, flexible dates, "best value" scoring, cancellation fee tiers, waitlist auto-booking, disruption offers, boarding pass with QR code, notifications, complaints, payment time-limit sweeper.

---

## 5. SSD / UI mapping (expanded use cases)

| SSD event (actor) | UI event | Controller method | Result displayed | Status |
|---|---|---|---|---|
| selectSearchFlight | sidebar "Search flights" | — | search form | Verified |
| searchFlight(dep, dest, date) | "Search flights" button | `FlightController.searchFlights` | flight cards / no flights / invalid criteria | Verified |
| selectFlight(flightNumber) | "Details" on a card | `getFlightDetails` | details dialog with Reserve | Verified |
| selectFlightsToCompare | tick "Compare", "Compare selected" | `compareFlights` | scored cards, best value | Verified |
| selectPreferredFlight | "Choose" | `getFlightDetails` | details dialog | Verified |
| selectReservedFlight | "Reserve" | `getAvailableSeats` | seat map / unavailable | Verified |
| selectSeat(seatNumber) | click a seat | `selectSeat` | summary / error | Verified |
| confirmReservation | "Confirm reservation" | `makeReservation` | pending reservation | Verified |
| proceedToPayment | "Proceed to payment" | `getPaymentAmount` | payment dialog | Verified |
| selectModifyReservation | sidebar "Modify reservation" | `getModifiableReservations` | eligible list | Verified |
| selectReservation / selectModification / selectNewFlight / confirmModification | table click, radio, seat or flight click, confirm | `getReservationDetails`, `getChangeOptions`, `checkChange`, `modifyReservation` | details, options, fare difference, confirmation | Verified |
| selectCancelReservation / selectReservation / confirmCancellation | sidebar, table, "Confirm cancellation" | `getCancellableReservations`, `getCancellationDetails`, `cancelReservation` | list, fee and refund, confirmation | Verified |
| selectApplyPromoCode / enterCode / confirmPromoCode | "Apply promo code", "Check code", "Apply code" | `validatePromoCode`, `applyPromoCode` | new total / error, updated summary | Verified |
| selectMakePayment / confirmPayment | "Pay now", "Pay …" + PIN | `getPaymentSummary`, `makePayment` | summary with countdown, confirmation / insufficient / not possible | Verified |
| selectManageUsers / selectAddUser / enterUserDetails | sidebar, "Add user", form OK | `search`, `addAccount` | table, form, confirmation / error | Verified |
| selectManageFlights / selectCreateFlight / enterFlightDetails | sidebar, "Create flight", form OK | `listFlights`, `createFlight` | table, form, flight number / error | Verified |
| selectViewReservations / selectReservation | sidebar, table click | `viewReservations`, `getReservationDetails` | list / none, details | Verified |
| selectTrackFlightStatus / enterFlightNumber | sidebar, "Track" | `trackFlightStatus` | status + log / not found / invalid | Verified |
| selectGenerateReport / selectReportType / enterReportCriteria / selectExportFormat | sidebar, type, "Generate", "Export" | `generateReport`, `exportReport` | table + chart / no data / invalid, export confirmation | Verified |

The UI technology is **JavaFX** (`ui.AeroLineApp`); the Swing UI was removed.

---

## 6. Rubric mapping

| Rubric criterion | Implementation evidence | Test / evidence | Status |
|---|---|---|---|
| User Interface (JavaFX) | 28 JavaFX classes in `ui`, one screen per SD UI lifeline, role-based sidebar, `aeroline.css` | `UiFlowIT` (4 flows, 29 screenshots in `target/ui-screenshots`) | Verified |
| Business Logic | Rules in the domain classes (amounts, fees, eligibility, promo, wallet) and controllers (locks, ownership) | `DomainModelTest` (13), `SequenceDiagramIT` (14) | Verified |
| OOP: encapsulation | Private fields; state changes only through methods (`confirm`, `deduct`, `reserve`, `changeStatus`) | unit tests | Verified |
| OOP: inheritance | `User` ← `Passenger`, `Admin`, `FlightOperationManager`; `AppException` ← `PersistenceException`, payment exceptions | | Verified |
| OOP: abstraction | abstract `User`; interfaces `DiscountStrategy`, `ReportExporter`, `PersistenceHandler`, `Screen` | | Verified |
| OOP: polymorphism | `getRole()`, `DiscountStrategy.apply`, `ReportExporter.export`, 17 `PersistenceHandler` implementations, `UserPersistenceHandler.save` by subtype | | Verified |
| Database | Parameterized SQL only, transactions with rollback, row locks, CHECK/UNIQUE/FK constraints, new `reports` table | `databaseFailureBecomesPersistenceException`, all integration tests | Verified |
| Architecture & Integration | `ui` (no SQL) → `controller` → `model` / `services` → `persistence` → MySQL | grep: no SQL or handler use in `ui`; `UiFlowIT` | Verified |
| Use Cases | All 12 SDs end to end through the UI and controllers | `SequenceDiagramIT`, `UiFlowIT` | Verified |
| Design-Code Consistency | Sections 3-5 | grep call-path check + tests | Verified (with the documented mappings in §1-§2) |
| GRASP | Controller: the SD controllers; Creator: `Passenger`→`Reservation`, `Flight`→`Seat`, `Wallet`→`Transaction`, `Reservation`→`ReservationChange`, `Flight`→`FlightHistory`; Information Expert: `Reservation.calculateFinalAmount`, `Wallet.hasSufficientBalance`, `Flight.isBookable`; Low Coupling / High Cohesion: UI → controller only, one handler per table; Protected Variations: `DiscountStrategy`, `ReportExporter`, `PersistenceHandler`, `DataBaseConnection` | | Verified |
| GoF | Strategy (`DiscountStrategy`, `ReportExporter`), Singleton (`DataBaseConnection`), Factory (`UserFactory`, `DiscountStrategy.forType`, `ReportExporter.create`) | unit + integration tests | Verified |
| Documentation | This file, `CHANGELOG.md`, `README.md` | | Partially implemented (waiting for the rubric PDF and the documentation template) |

## 7. Test evidence

Command: `./run-tests.sh` (recreates AeroLineDB from `Table Creation.sql` + `Dummy data Inserter.sql`, compiles, runs JUnit 5).
Environment of the recorded run: OpenJDK 25.0.5, OpenJFX 11 (runtime library available here), MariaDB 10.11 with MariaDB Connector/J 2.7.6, Xvfb. Result: **31 tests, 31 successful, 0 failed**.

| Suite | Tests | What it covers |
|---|---|---|
| `model.DomainModelTest` | 13 | Seat layout, status moves, reschedule, bookable, reservation creation, fares and discounts, Strategy, wallet transactions and overdraft, confirm/cancel/fees, change and fare difference, eligibility, login and roles |
| `integration.SequenceDiagramIT` | 14 | SD1-SD12 with alternative paths, waitlist auto-booking, airline cancellation with offers and refunds, sweeper, role restrictions, invalid input, database failure and rollback |
| `ui.UiFlowIT` | 4 | Passenger (SD1, 2, 3, 6, 7, 10, 4, 5, 11), Admin (SD8 incl. duplicate error), Manager (SD9, SD12 with PDF export), role restriction; screenshots |

Not verified here: the build with Maven (Maven Central is not reachable in this environment), MySQL 8.4 itself (MariaDB was used), MySQL Connector/J 26.10, and JavaFX 25 (JavaFX 11 was used to run the screens). See README "Build and run".
