import { Link, Navigate, useNavigate } from 'react-router'
import { AuthCard } from '../components/layout/AuthCard'
import { RegisterForm } from '../features/auth/RegisterForm'
import { loginPath, useReturnPath } from '../features/auth/returnPath'
import { useAuth } from '../features/auth/useAuth'
import { textLink as linkClasses } from '../components/linkStyles'
import { statusTones } from '../components/statusTones'
import { useI18n } from '../i18n/useI18n'

export function RegisterPage() {
  const { state } = useAuth()
  const { t } = useI18n()
  const navigate = useNavigate()
  // Kept from the login page, so a new account also comes back to the requested page.
  const returnTo = useReturnPath()

  if (state.status === 'authenticated') {
    return <Navigate to={returnTo} replace />
  }

  return (
    <AuthCard
      title={t('register.title')}
      description={
        <p className={`rounded-control border px-3.5 py-3 ${statusTones.warning}`}>
          {t('register.disclaimer')}
        </p>
      }
      footer={
        <>
          {t('register.haveAccount')}{' '}
          <Link to={loginPath(returnTo)} className={linkClasses}>
            {t('common.signIn')}
          </Link>
        </>
      }
    >
      {/* Registration signs the user in, so the account is shown right away. */}
      <RegisterForm onSuccess={() => navigate(returnTo, { replace: true })} />
    </AuthCard>
  )
}
