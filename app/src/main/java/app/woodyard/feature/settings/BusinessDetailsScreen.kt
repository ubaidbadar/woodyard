package app.woodyard.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.woodyard.data.BusinessDetails
import app.woodyard.data.useLive
import app.woodyard.app.useRepo
import app.woodyard.feature.common.PhotoCircle
import app.woodyard.platform.PhotoKind
import app.woodyard.navigation.LocalRouter
import app.woodyard.ui.components.FieldError
import app.woodyard.ui.form.Form
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SkeletonForm
import app.woodyard.ui.components.SkeletonScreen
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.schema

private const val TITLE = "Business details"

/** The owner changes the business name, phone, office address and logo. */
@Composable
fun BusinessDetailsScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    val existing = useLive { repo.businessDetails() }
    val details = existing.data ?: return SkeletonScreen(TITLE) { SkeletonForm(3) }

    Form(
        defaultValues = mapOf(
            "name" to details.name, "phone" to details.phone,
            "address" to details.officeAddress, "logo" to details.logoPhotoId,
        ),
        schema = schema { required("name", "Type the business name.") },
        onSubmit = {
            repo.saveBusiness(BusinessDetails(data.string("name"), data.string("phone"), data.string("address"), data.get("logo")))
            router.back()
        },
    ) {
        Screen(
            top = { TopBar(TITLE) },
            bottom = {
                Column {
                    (error ?: errors.values.firstOrNull())?.let {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { FieldError(it) }
                    }
                    SaveBar { PrimaryButton("Save", submit, Modifier.fillMaxWidth(), loading = loading) }
                }
            },
        ) {
            val logo = register<String?>("logo")
            PhotoCircle(logo.value, logo.onChange, kind = PhotoKind.Logo,
                onRemove = { logo.onChange(null) }, remote = { repo.photo(it) })
            TextInput(register("name"), "Business name")
            TextInput(register("phone"), "Phone", keyboard = KeyboardType.Phone, placeholder = "0300 1234567")
            TextInput(register("address"), "Office address")
        }
    }
}
