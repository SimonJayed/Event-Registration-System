import { useEffect, useState, type FormEvent } from 'react'
import { api } from '../../api/client'
import type { ResetStaffPasswordResponse, StaffRole, StaffUserAccount } from '../../api/types'
import { useAuth } from '../../auth/useAuth'
import { Icon } from '../../components/Icons'
import { KebabMenu } from '../../components/KebabMenu'
import { Modal } from '../../components/Modal'
import { PaginationBar } from '../../components/PaginationBar'
import { PasswordInput } from '../../components/PasswordInput'
import { EmptyState, ErrorState, Notice, SkeletonList } from '../../components/States'
import { formatDateOnly } from '../../utils/DateTime'
import { paginateItems } from '../../utils/pagination'
import { messageFrom } from '../../utils/staffHelpers'

interface StaffFormState {
  name: string
  username: string
  role: StaffRole
  password: string
}

const EMPTY_FORM: StaffFormState = {
  name: '',
  username: '',
  role: 'DOOR_STAFF',
  password: '',
}

function getInitials(name: string) {
  const words = name.trim().split(/\s+/).filter(Boolean)
  if (words.length === 0) return 'S'
  if (words.length === 1) return words[0].slice(0, 2).toUpperCase()
  return `${words[0][0]}${words[1][0]}`.toUpperCase()
}

export function StaffManagementPage() {
  const { staff } = useAuth()
  const isOrganizer = staff?.role === 'ORGANIZER'
  const [reloadKey, setReloadKey] = useState(0)
  const [users, setUsers] = useState<StaffUserAccount[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [search, setSearch] = useState('')
  const [roleFilter, setRoleFilter] = useState<'ALL' | StaffRole>('ALL')
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)

  const [formOpen, setFormOpen] = useState(false)
  const [editingUser, setEditingUser] = useState<StaffUserAccount | null>(null)
  const [form, setForm] = useState<StaffFormState>(EMPTY_FORM)
  const [saving, setSaving] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)

  const [deleteTarget, setDeleteTarget] = useState<StaffUserAccount | null>(null)
  const [deleting, setDeleting] = useState(false)
  const [resetTarget, setResetTarget] = useState<StaffUserAccount | null>(null)
  const [resetResult, setResetResult] = useState<ResetStaffPasswordResponse | null>(null)
  const [copiedTempPassword, setCopiedTempPassword] = useState(false)
  const [resetError, setResetError] = useState<string | null>(null)
  const [resetting, setResetting] = useState(false)
  const [actionSuccess, setActionSuccess] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)

  useEffect(() => {
    if (!isOrganizer) return
    let active = true
    api.staff.users
      .list()
      .then((result) => {
        if (!active) return
        setUsers(result)
        setError(null)
      })
      .catch((cause: unknown) => {
        if (!active) return
        setError(messageFrom(cause, 'Staff accounts could not be loaded.'))
      })
    return () => {
      active = false
    }
  }, [isOrganizer, reloadKey])

  function openCreateModal() {
    setEditingUser(null)
    setForm(EMPTY_FORM)
    setFormError(null)
    setFormOpen(true)
  }

  function openEditModal(user: StaffUserAccount) {
    setEditingUser(user)
    setForm({
      name: user.name,
      username: user.username,
      role: user.role,
      password: '',
    })
    setFormError(null)
    setFormOpen(true)
  }

  async function handleFormSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setFormError(null)
    setActionSuccess(null)
    setActionError(null)

    const trimmedName = form.name.trim()
    const trimmedUsername = form.username.trim()
    if (!trimmedName) {
      setFormError('Name is required.')
      return
    }
    if (!editingUser && !trimmedUsername) {
      setFormError('Username is required.')
      return
    }
    if (!editingUser && form.password.length < 8) {
      setFormError('Password must be at least 8 characters.')
      return
    }

    setSaving(true)
    try {
      if (editingUser) {
        const updated = await api.staff.users.update(editingUser.id, {
          name: trimmedName,
          role: form.role,
        })
        setActionSuccess(`Updated ${updated.name}.`)
      } else {
        const created = await api.staff.users.create({
          name: trimmedName,
          username: trimmedUsername,
          password: form.password,
          role: form.role,
        })
        setActionSuccess(`Added ${created.name} (${created.username}).`)
      }
      setFormOpen(false)
      setReloadKey((k) => k + 1)
    } catch (cause: unknown) {
      setFormError(messageFrom(cause, 'Staff account could not be saved.'))
    } finally {
      setSaving(false)
    }
  }

  function openResetModal(member: StaffUserAccount) {
    setResetTarget(member)
    setResetResult(null)
    setCopiedTempPassword(false)
    setResetError(null)
  }

  function closeResetModal() {
    if (resetting) return
    setResetTarget(null)
    setResetResult(null)
    setCopiedTempPassword(false)
    setResetError(null)
  }

  async function handleResetPassword() {
    if (!resetTarget) return
    setResetError(null)
    setResetting(true)
    setActionSuccess(null)
    setActionError(null)
    try {
      const result = await api.staff.users.resetPassword(resetTarget.id)
      setResetResult(result)
      setActionSuccess(`Generated a one-time temporary password for ${resetTarget.name}.`)
    } catch (cause: unknown) {
      setResetError(messageFrom(cause, 'Password could not be reset.'))
    } finally {
      setResetting(false)
    }
  }

  async function handleCopyTempPassword() {
    if (!resetResult) return
    try {
      await navigator.clipboard.writeText(resetResult.temporaryPassword)
      setCopiedTempPassword(true)
    } catch {
      setCopiedTempPassword(false)
    }
  }

  async function handleConfirmDelete() {
    if (!deleteTarget) return
    setDeleting(true)
    setActionSuccess(null)
    setActionError(null)
    try {
      await api.staff.users.remove(deleteTarget.id)
      setActionSuccess(`Removed ${deleteTarget.name}.`)
      setDeleteTarget(null)
      setReloadKey((k) => k + 1)
    } catch (cause: unknown) {
      setActionError(messageFrom(cause, 'Staff account could not be removed.'))
      setDeleteTarget(null)
    } finally {
      setDeleting(false)
    }
  }

  const normalizedSearch = search.trim().toLowerCase()
  const filteredUsers = (users ?? []).filter((u) => {
    if (roleFilter !== 'ALL' && u.role !== roleFilter) return false
    if (!normalizedSearch) return true
    return (
      u.name.toLowerCase().includes(normalizedSearch) ||
      u.username.toLowerCase().includes(normalizedSearch)
    )
  })
  const pagination = paginateItems(filteredUsers, page, pageSize)

  return (
    <main id="main-content" tabIndex={-1} className="staff-content-width flex-1 py-8 sm:py-10">
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
        <h1 className="staff-page-title">Staff</h1>
        {isOrganizer && (
          <button
            className="button-primary button-sm shrink-0"
            onClick={openCreateModal}
            type="button"
          >
            <Icon name="plus" size={16} />
            Add staff
          </button>
        )}
      </div>

      {!isOrganizer ? (
        <Notice tone="error">Only organizers can manage staff accounts.</Notice>
      ) : (
        <>
          <div className="mb-6 grid gap-4 sm:grid-cols-2">
            <div className="rounded-2xl border border-line bg-paper p-5">
              <span className="status-pill status-available">Organizer</span>
              <p className="mt-2.5 text-sm text-muted">
                Manages events, attendees and staff accounts.
              </p>
            </div>
            <div className="rounded-2xl border border-line bg-paper p-5">
              <span className="status-pill status-available">Door staff</span>
              <p className="mt-2.5 text-sm text-muted">
                Checks attendees in at the event.
              </p>
            </div>
          </div>
          <div className="mb-6 flex flex-wrap items-center gap-2.5">
            <label className="search-field w-full sm:w-72">
              <Icon name="search" size={17} />
              <span className="sr-only">Search staff</span>
              <input
                onChange={(e) => {
                  setSearch(e.target.value)
                  setPage(1)
                }}
                placeholder="Search name or username"
                type="search"
                value={search}
              />
            </label>
            <label className="sr-only" htmlFor="staff-role-filter">
              Filter by role
            </label>
            <select
              className="field-control min-h-10 w-auto py-1.5 text-sm"
              id="staff-role-filter"
              onChange={(e) => {
                setRoleFilter(e.target.value as 'ALL' | StaffRole)
                setPage(1)
              }}
              value={roleFilter}
            >
              <option value="ALL">All roles</option>
              <option value="ORGANIZER">Organizer</option>
              <option value="DOOR_STAFF">Door staff</option>
            </select>
          </div>

          {actionSuccess && (
            <div className="mb-5">
              <Notice tone="success">{actionSuccess}</Notice>
            </div>
          )}
          {actionError && (
            <div className="mb-5">
              <Notice tone="error">{actionError}</Notice>
            </div>
          )}

          {users === null && !error && <SkeletonList message="Loading staff accounts" />}
          {error && (
            <ErrorState message={error} onRetry={() => setReloadKey((k) => k + 1)} />
          )}
          {users !== null && !error && filteredUsers.length === 0 && (
            <EmptyState
              title="No matching staff accounts"
              message="Try clearing your search or selecting another role."
            />
          )}

          {users !== null && !error && pagination.items.length > 0 && (
            <>
              <div className="registration-cards sm:hidden">
                {pagination.items.map((member) => {
                  const isSelf = member.username === staff?.username
                  return (
                    <article key={member.id} className="registration-card">
                      <div className="registration-card-head">
                        <div>
                          <h2 className="text-base font-semibold text-ink">{member.name}</h2>
                          <p className="text-xs text-muted">{member.username}</p>
                        </div>
                        <span
                          className={`status-pill ${
                            member.role === 'ORGANIZER' ? 'status-available' : 'status-neutral'
                          }`}
                        >
                          {member.role === 'ORGANIZER' ? 'Organizer' : 'Door staff'}
                        </span>
                      </div>
                      <div className="mt-3 flex justify-end">
                        <KebabMenu
                          items={[
                            { label: 'Edit', onClick: () => openEditModal(member) },
                            {
                              label: 'Remove',
                              tone: 'danger',
                              disabled: isSelf,
                              onClick: () => setDeleteTarget(member),
                            },
                          ]}
                          label={`Actions for ${member.name}`}
                        />
                      </div>
                    </article>
                  )
                })}
              </div>

              <div className="attendee-table-wrap hidden sm:block">
                <table className="attendee-table">
                  <caption className="sr-only">Staff accounts</caption>
                  <thead>
                    <tr>
                      <th scope="col">Name</th>
                      <th scope="col">Username</th>
                      <th scope="col">Role</th>
                      <th scope="col">Created</th>
                      <th scope="col" className="text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody>
                    {pagination.items.map((member) => {
                      const isSelf = member.username === staff?.username
                      return (
                        <tr key={member.id}>
                          <td>
                            <div className="flex items-center gap-3">
                              <span
                                aria-hidden="true"
                                className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-blue-soft text-xs font-semibold text-blue-primary"
                              >
                                {getInitials(member.name)}
                              </span>
                              <div>
                                <span className="font-semibold text-ink">{member.name}</span>
                                {isSelf && (
                                  <span className="ml-1.5 text-xs font-normal text-muted">(You)</span>
                                )}
                              </div>
                            </div>
                          </td>
                          <td className="text-muted">{member.username}</td>
                          <td>
                            <span className="status-pill status-available">
                              {member.role === 'ORGANIZER' ? 'Organizer' : 'Door staff'}
                            </span>
                          </td>
                          <td className="whitespace-nowrap text-muted">
                            {formatDateOnly(member.createdAt)}
                          </td>
                          <td className="text-right">
                            <KebabMenu
                              items={[
                                { label: 'Edit', onClick: () => openEditModal(member) },
                                ...(!isSelf
                                  ? [
                                      {
                                        label: 'Reset password',
                                        onClick: () => openResetModal(member),
                                      },
                                    ]
                                  : []),
                                {
                                  label: 'Remove',
                                  tone: 'danger' as const,
                                  disabled: isSelf,
                                  onClick: () => setDeleteTarget(member),
                                },
                              ]}
                              label={`Actions for ${member.name}`}
                            />
                          </td>
                        </tr>
                      )
                    })}
                  </tbody>
                </table>
              </div>

              <PaginationBar
                endIndex={pagination.endIndex}
                itemLabel="staff accounts"
                onPageChange={setPage}
                onPageSizeChange={(nextSize) => {
                  setPageSize(nextSize)
                  setPage(1)
                }}
                page={pagination.page}
                pageSize={pageSize}
                startIndex={pagination.startIndex}
                totalItems={pagination.totalItems}
                totalPages={pagination.totalPages}
              />
            </>
          )}
        </>
      )}

      <Modal
        maxWidthClass="max-w-md"
        onClose={() => {
          if (!saving) setFormOpen(false)
        }}
        open={formOpen}
        titleId="staff-form-modal-title"
      >
        <div className="border-b border-line pb-4 pr-10">
          <h2 className="text-xl font-bold text-ink" id="staff-form-modal-title">
            {editingUser ? 'Edit staff account' : 'Add staff member'}
          </h2>
          <p className="mt-1 text-sm text-muted">
            {editingUser ? editingUser.username : 'New organizer or door staff account'}
          </p>
        </div>
        <form className="mt-5 space-y-4" onSubmit={(e) => void handleFormSubmit(e)}>
          {formError && <Notice tone="error">{formError}</Notice>}
          <div>
            <label className="field-label" htmlFor="staff-name-input">
              Full name
            </label>
            <input
              className="field-control mt-1"
              id="staff-name-input"
              onChange={(e) => setForm({ ...form, name: e.target.value })}
              required
              type="text"
              value={form.name}
            />
          </div>
          {!editingUser && (
            <div>
              <label className="field-label" htmlFor="staff-username-input">
                Username
              </label>
              <input
                className="field-control mt-1"
                id="staff-username-input"
                onChange={(e) => setForm({ ...form, username: e.target.value })}
                required
                type="text"
                value={form.username}
              />
            </div>
          )}
          <div>
            <label className="field-label" htmlFor="staff-role-input">
              Role
            </label>
            <select
              className="field-control mt-1"
              disabled={editingUser?.username === staff?.username}
              id="staff-role-input"
              onChange={(e) => setForm({ ...form, role: e.target.value as StaffRole })}
              value={form.role}
            >
              <option value="DOOR_STAFF">Door staff</option>
              <option value="ORGANIZER">Organizer</option>
            </select>
            {editingUser?.username === staff?.username && (
              <p className="mt-1.5 text-xs text-muted">
                You can&apos;t change your own role.
              </p>
            )}
          </div>
          {!editingUser && (
            <div>
              <label className="field-label" htmlFor="staff-password-input">
                Password
              </label>
              <PasswordInput
                autoComplete="new-password"
                className="mt-1"
                id="staff-password-input"
                minLength={8}
                onChange={(e) => setForm({ ...form, password: e.target.value })}
                placeholder="At least 8 characters"
                required
                value={form.password}
              />
              <p className="mt-1.5 text-xs text-muted">Use at least 8 characters.</p>
            </div>
          )}
          <div className="mt-6 flex justify-end gap-2.5 border-t border-line pt-4">
            <button
              className="button-secondary button-sm"
              disabled={saving}
              onClick={() => setFormOpen(false)}
              type="button"
            >
              Cancel
            </button>
            <button className="button-primary button-sm" disabled={saving} type="submit">
              {saving ? 'Saving' : editingUser ? 'Save changes' : 'Create account'}
            </button>
          </div>
        </form>
      </Modal>

      <Modal
        maxWidthClass="max-w-md"
        onClose={() => {
          if (!deleting) setDeleteTarget(null)
        }}
        open={deleteTarget !== null}
        showCloseButton={false}
        titleId="staff-delete-modal-title"
      >
        {deleteTarget && (
          <div>
            <h2 className="text-lg font-semibold text-ink" id="staff-delete-modal-title">
              Remove {deleteTarget.name}?
            </h2>
            <p className="mt-2 text-sm leading-6 text-muted">
              {deleteTarget.username} will no longer be able to sign in to the staff console.
            </p>
            <div className="mt-6 flex justify-end gap-2">
              <button
                className="button-secondary button-sm"
                disabled={deleting}
                onClick={() => setDeleteTarget(null)}
                type="button"
              >
                Keep account
              </button>
              <button
                className="button-danger button-sm"
                disabled={deleting}
                onClick={() => void handleConfirmDelete()}
                type="button"
              >
                {deleting ? 'Removing' : 'Remove account'}
              </button>
            </div>
          </div>
        )}
      </Modal>

      <Modal
        maxWidthClass="max-w-md"
        onClose={closeResetModal}
        open={resetTarget !== null}
        titleId="staff-reset-modal-title"
      >
        {resetTarget && (
          <div>
            <h2 className="text-lg font-semibold text-ink" id="staff-reset-modal-title">
              Reset password for {resetTarget.name}
            </h2>
            <p className="mt-1 text-sm text-muted">{resetTarget.username}</p>
            {resetError && (
              <div className="mt-4">
                <Notice tone="error">{resetError}</Notice>
              </div>
            )}
            {resetResult ? (
              <div className="mt-4 space-y-4">
                <Notice tone="success">
                  Temporary password generated. This is shown only once and will not be displayed again.
                </Notice>
                <div className="rounded-xl border border-line bg-surface p-3.5">
                  <p className="text-xs font-medium uppercase tracking-wide text-muted">
                    One-time temporary password
                  </p>
                  <div className="mt-2 flex items-center justify-between gap-2">
                    <code className="code-text break-all text-base font-semibold text-ink">
                      {resetResult.temporaryPassword}
                    </code>
                    <button
                      className="button-secondary button-sm shrink-0"
                      onClick={() => void handleCopyTempPassword()}
                      type="button"
                    >
                      <Icon name="copy" size={14} />
                      {copiedTempPassword ? 'Copied' : 'Copy'}
                    </button>
                  </div>
                </div>
                <p className="text-xs leading-5 text-muted">
                  Send this temporary password to {resetResult.name} through a private channel. Existing
                  sessions were invalidated, and they will be required to set a new password upon sign-in.
                </p>
                <div className="flex justify-end pt-2">
                  <button
                    className="button-primary button-sm"
                    onClick={closeResetModal}
                    type="button"
                  >
                    Done
                  </button>
                </div>
              </div>
            ) : (
              <div className="mt-4 space-y-4">
                <p className="text-sm leading-6 text-muted">
                  Generate a random, single-use temporary password for this account. Their active
                  sessions will be signed out immediately, and they must choose a new password on next
                  sign-in.
                </p>
                <div className="mt-6 flex justify-end gap-2">
                  <button
                    className="button-secondary button-sm"
                    disabled={resetting}
                    onClick={closeResetModal}
                    type="button"
                  >
                    Cancel
                  </button>
                  <button
                    className="button-primary button-sm"
                    disabled={resetting}
                    onClick={() => void handleResetPassword()}
                    type="button"
                  >
                    {resetting ? 'Generating' : 'Generate temporary password'}
                  </button>
                </div>
              </div>
            )}
          </div>
        )}
      </Modal>
    </main>
  )
}
