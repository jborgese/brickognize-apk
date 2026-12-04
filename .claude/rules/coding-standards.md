# Coding Standards

**Canonical document:** [`docs/CODING_STANDARDS.md`](../../docs/CODING_STANDARDS.md)

Read it before implementing features in this repo. It encodes established patterns (screens and ViewModels, use cases, repositories, Room, legacy/intentional inconsistencies, testing matrix) and links to area-specific rules — do not reinvent parallel conventions.

**Precedence:** ticket/spec → `CODING_STANDARDS.md` → area rule in `.claude/rules/` → agent role → skills.

**Quick anchors:** new screen = `ui/history/` (`HistoryScreen.kt` + `HistoryViewModel.kt`); use case = `domain/usecase/GetAllBinLocationsUseCase.kt`; repository = `data/repository/BinLocationRepository.kt`; Room write without REPLACE = `PartDao.insertPartIfAbsent` + `updatePartFields`; migration = `data/local/migrations/DatabaseMigrations.kt`.
